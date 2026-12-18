package giaction.mixin;

import giaction.movement.ActionMotion;
import giaction.attack.sword_common_1.SwordStage;
import giaction.world.MobStats;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntSupplier;

@Mixin(LivingEntity.class)
abstract class LivingMobStatsMixin implements MobStats {
    @Unique private static final String giaction$saveKey = "GIActionMobStats";
    @Unique private static final EntityDataAccessor<Integer> giaction$levelData =
            SynchedEntityData.defineId(LivingEntity.class, EntityDataSerializers.INT);
    @Unique private static final EntityDataAccessor<Integer> giaction$coopData =
            SynchedEntityData.defineId(LivingEntity.class, EntityDataSerializers.INT);
    @Unique private static final EntityDataAccessor<Optional<UUID>> giaction$targetData =
            SynchedEntityData.defineId(LivingEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    @Unique private static final EntityDataAccessor<Optional<UUID>> giaction$bossData =
            SynchedEntityData.defineId(LivingEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    @Unique private boolean giaction$initialized;
    @Unique private Integer giaction$specifiedLevel;
    @Unique private DamageSource giaction$landingSource;

    @Shadow
    private SoundEvent getFallDamageSound(int damage) {
        throw new AssertionError();
    }

    @Shadow protected abstract void playBlockFallSound();

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void giaction$define(CallbackInfo callback) {
        var data = giaction$self().getEntityData();
        data.define(giaction$levelData, BASE_LEVEL);
        data.define(giaction$coopData, 1);
        data.define(giaction$targetData, Optional.empty());
        data.define(giaction$bossData, Optional.empty());
    }

    @Inject(method = "readAdditionalSaveData", at = @At("HEAD"))
    private void giaction$read(CompoundTag tag, CallbackInfo callback) {
        if (!MobStats.appliesTo(giaction$self())) {
            return;
        }
        if (tag.contains("level", Tag.TAG_ANY_NUMERIC)) {
            giaction$specifiedLevel = tag.getInt("level");
        }
        if (tag.contains(giaction$saveKey, Tag.TAG_COMPOUND)) {
            var stats = tag.getCompound(giaction$saveKey);
            var data = giaction$self().getEntityData();
            data.set(giaction$levelData, stats.contains("Level", Tag.TAG_INT) ? stats.getInt("Level") : BASE_LEVEL);
            data.set(giaction$coopData, Mth.clamp(stats.getInt("Players"), 1, MAX_COOP_PLAYERS));
            giaction$initialized = true;
        }
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void giaction$write(CompoundTag tag, CallbackInfo callback) {
        if (giaction$initialized) {
            CompoundTag stats = new CompoundTag();
            if (giaction$level() != BASE_LEVEL) {
                stats.putInt("Level", giaction$level());
            }
            stats.putInt("Players", giaction$coopPlayers());
            tag.put(giaction$saveKey, stats);
        }
    }

    @Inject(method = "maxUpStep", at = @At("RETURN"), cancellable = true)
    private void giaction$step(CallbackInfoReturnable<Float> callback) {
        if (giaction$self() instanceof Player player && ActionMotion.of(player).giaction$active()
                && !player.isPassenger() && !player.isShiftKeyDown() && callback.getReturnValueF() < 1F) {
            callback.setReturnValue(1F);
        }
    }

    @Inject(method = "getMaxHealth", at = @At("RETURN"), cancellable = true)
    private void giaction$scaleMaxHealth(CallbackInfoReturnable<Float> callback) {
        if (MobStats.appliesTo(giaction$self())) {
            callback.setReturnValue(MobStats.maxHealth(callback.getReturnValueF(), giaction$level(),
                    giaction$coopPlayers()) * (giaction.world.TargetRules.friendly(giaction$self()) ? 0.1F : 1F));
        }
    }

    @Inject(method = "getDamageAfterArmorAbsorb", at = @At("HEAD"), cancellable = true)
    private void giaction$ignoreArmor(DamageSource source, float damage, CallbackInfoReturnable<Float> callback) {
        LivingEntity entity = giaction$self();
        if (MobStats.appliesTo(entity) || entity instanceof Player) {
            callback.setReturnValue(damage);
        }
    }

    @Inject(method = "causeFallDamage", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;calculateFallDamage(FF)I"), cancellable = true)
    private void giaction$damageOnLanding(float distance, float surfaceMultiplier, DamageSource source,
                                         CallbackInfoReturnable<Boolean> callback) {
        LivingEntity entity = giaction$self();
        if (!source.is(DamageTypes.FALL) || entity.getType().is(EntityTypeTags.FALL_DAMAGE_IMMUNE)
                || !(MobStats.appliesTo(entity) || entity instanceof Player)) {
            return;
        }

        int featherFalling = EnchantmentHelper.getEnchantmentLevel(Enchantments.FALL_PROTECTION, entity);
        // The server may already have entered IMPACT when the landing packet settles fall damage.
        SwordStage attack = entity instanceof Player player
                ? ActionMotion.of(player).giaction$attack() : SwordStage.NONE;
        boolean plunge = attack == SwordStage.PLUNGE || attack == SwordStage.IMPACT;
        double fraction = plunge ? Math.min(0.5, Math.max(0, distance - 20.0) * 0.025)
                : Math.max(0, distance - 10.0) * 0.05;
        double feather = Math.pow(0.8, featherFalling);
        float damage = (float) Math.min(Float.MAX_VALUE, entity.getMaxHealth() * (fraction * feather) * surfaceMultiplier);
        if (damage <= 0) {
            callback.setReturnValue(false);
            return;
        }

        var trace = giaction.world.DamageDebug.begin(entity, source);
        if (trace != null) {
            var units = entity instanceof Player ? giaction.world.HealthUnits.CHARACTER : giaction.world.HealthUnits.MOB;
            trace.base("max_health", units.display(entity.getMaxHealth()));
            trace.factor("fall", fraction);
            if (feather != 1) trace.factor("feather", feather);
            if (surfaceMultiplier != 1) trace.factor("surface", surfaceMultiplier);
        }
        entity.playSound(getFallDamageSound((int) Math.ceil(damage)), 1, 1);
        playBlockFallSound();
        DamageSource previousSource = giaction$landingSource;
        giaction$landingSource = source;
        try {
            entity.hurt(source, damage);
        } finally {
            giaction$landingSource = previousSource;
        }
        callback.setReturnValue(true);
    }

    @Redirect(method = "getDamageAfterMagicAbsorb", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getDamageProtection(Ljava/lang/Iterable;Lnet/minecraft/world/damagesource/DamageSource;)I"))
    private int giaction$excludeVanillaFeatherFalling(Iterable<ItemStack> armor, DamageSource source) {
        int protection = EnchantmentHelper.getDamageProtection(armor, source);
        // The highest Fire Protection level is already included in Pyro resistance.
        if (source.is(net.minecraft.tags.DamageTypeTags.IS_FIRE)) {
            var fire = Enchantments.FIRE_PROTECTION;
            for (ItemStack stack : armor)
                protection -= fire.getDamageProtection(EnchantmentHelper.getItemEnchantmentLevel(fire, stack), source);
        }
        if (giaction$isLandingDamage(source)) {
            for (ItemStack stack : armor) {
                var featherFalling = Enchantments.FALL_PROTECTION;
                int level = EnchantmentHelper.getItemEnchantmentLevel(featherFalling, stack);
                protection -= featherFalling.getDamageProtection(level, source);
            }
        }
        return protection;
    }

    @Redirect(method = "dropFromLootTable", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/storage/loot/LootTable;getRandomItems(Lnet/minecraft/world/level/storage/loot/LootParams;JLjava/util/function/Consumer;)V"))
    private void giaction$scaleLoot(LootTable table, LootParams params, long seed, Consumer<ItemStack> output) {
        LivingEntity entity = giaction$self();
        double multiplier = MobStats.lootMultiplier(giaction$level());
        if (!MobStats.appliesTo(entity) || multiplier == 1) {
            table.getRandomItems(params, seed, output);
            return;
        }
        table.getRandomItems(params, seed, stack -> {
            int maxSize = stack.getMaxStackSize();
            // A manually summoned extreme level must not allocate an unbounded number of item entities.
            double expected = Math.min(stack.getCount() * multiplier, maxSize * 256.0);
            int count = (int) expected;
            if (expected > count && entity.getRandom().nextDouble() < expected - count) {
                count++;
            }
            while (count > 0) {
                int size = Math.min(count, maxSize);
                output.accept(stack.copyWithCount(size));
                count -= size;
            }
        });
    }

    @Override
    public int giaction$level() {
        return giaction$self().getEntityData().get(giaction$levelData);
    }

    @Override
    public int giaction$coopPlayers() {
        return giaction$self().getEntityData().get(giaction$coopData);
    }

    @Override
    public Optional<UUID> giaction$targetPlayer() {
        return giaction$self().getEntityData().get(giaction$targetData);
    }

    @Override
    public Optional<UUID> giaction$bossEvent() {
        return giaction$self().getEntityData().get(giaction$bossData);
    }

    @Override
    public boolean giaction$isLandingDamage(DamageSource source) {
        return source == giaction$landingSource;
    }

    @Override
    public void giaction$initialize(IntSupplier randomLevel, boolean loadedFromDisk, int players) {
        int level = giaction$specifiedLevel != null ? giaction$specifiedLevel
                : giaction$initialized ? giaction$level() : loadedFromDisk ? BASE_LEVEL : randomLevel.getAsInt();
        giaction$resize(level, players);
        giaction$initialized = true;
        giaction$specifiedLevel = null;
    }

    @Override
    public void giaction$update(int players, Optional<UUID> targetPlayer, Optional<UUID> bossEvent) {
        giaction$resize(giaction$level(), players);
        var data = giaction$self().getEntityData();
        data.set(giaction$targetData, targetPlayer);
        data.set(giaction$bossData, bossEvent);
    }

    @Unique
    private void giaction$resize(int level, int players) {
        if (level == giaction$level() && players == giaction$coopPlayers()) {
            return;
        }
        LivingEntity entity = giaction$self();
        double percent = entity.getHealth() / (double) entity.getMaxHealth();
        var data = entity.getEntityData();
        data.set(giaction$levelData, level);
        data.set(giaction$coopData, players);
        entity.setHealth((float) (percent * entity.getMaxHealth()));
    }

    @Unique
    private LivingEntity giaction$self() {
        return (LivingEntity) (Object) this;
    }
}
