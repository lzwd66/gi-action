package giaction.world;

import giaction.GIAction;
import giaction.element.*;
import giaction.artifact.ArtifactStat;
import giaction.party.PartyConfiguration;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Per-victim metadata travels with the hit, including through nested Forge damage callbacks. */
public final class CharacterHit extends DamageSource {
    public static final ResourceKey<DamageType> STRIKE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "strike"));
    final boolean critical;
    final Vec3 point;
    final int color;
    public final Element element;

    private CharacterHit(ServerPlayer player, boolean critical, Vec3 point, int color, Element element) {
        super(player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(STRIKE), player);
        this.critical = critical;
        this.point = point;
        this.color = color;
        this.element = element;
    }

    public static boolean wave(ServerPlayer player, PartyConfiguration party, LivingEntity mob, Element element,
                               double scale, double units, double bonus) {
        var character = party.selected();
        var stats = party.stats(character);
        var crit = player.getRandom().nextDouble() < stats.total(ArtifactStat.CRIT_RATE) / 100;
        var point = mob.getBoundingBox().getCenter();
        var hit = new CharacterHit(player, crit, point, element.color(), element);
        var origin = new ReactionDamage.Origin(player.getUUID(), character.id(), party.levels().level(character),
                stats.total(ArtifactStat.ELEMENTAL_MASTERY));
        var reaction = Reactions.apply(mob, element, units, origin);
        double amp = Reactions.amplification(reaction, origin.mastery());
        double defense = ReactionDamage.defense(mob,
                party.levels().level(character));
        if (mob instanceof net.minecraft.world.entity.decoration.ArmorStand) return true;
        double damage = hit.calculate(mob, stats.total(ArtifactStat.ATK), scale,
                1 + bonus + stats.total(ArtifactStat.valueOf(element.name())) / 100,
                stats.total(ArtifactStat.CRIT_DMG) / 100, defense, reaction, origin, amp);
        return mob.hurt(hit, (float) (mob instanceof ServerPlayer ? HealthUnits.CHARACTER : HealthUnits.MOB).vanilla(damage));
    }

    private double calculate(LivingEntity target, double power, double scale, double bonus, double critDamage,
                             double defense, ElementGauge.Result reaction, ReactionDamage.Origin origin, double amp) {
        double extra = reaction == null ? 0 : ReactionDamage.additive(reaction, origin);
        double resistance = ReactionDamage.resistance(target, element);
        var trace = DamageDebug.begin(target, this);
        if (trace != null) {
            trace.base("attack", power);
            trace.factor("talent", scale);
            if (reaction != null) trace.reactions(reaction, origin.mastery(), extra, amp);
            if (bonus != 1) trace.factor("bonus", Math.max(0, bonus));
            if (critical) trace.factor("crit", 1 + critDamage);
            trace.factor("defense", defense);
            if (resistance != 0) trace.factor("resistance", DamageFormula.resistance(resistance));
        }
        return DamageFormula.damage(power * scale + extra, 1, bonus, critical, critDamage, resistance, defense, 0, amp);
    }

    public record Attack(ServerPlayer player, double power, double rate, double critDamage,
                         int level, double multiplier, int color, double physical) {
        public void hit(LivingEntity mob, Vec3 point) {
            boolean crit = player.getRandom().nextDouble() < rate;
            double defense = ReactionDamage.defense(mob, level);
            var hit = new CharacterHit(player, crit, point, color, Element.NEUTRAL);
            double damage = hit.calculate(mob, power, multiplier, 1 + ElementCombat.bonus(player) + physical,
                    critDamage, defense, null, null, 1);
            mob.hurt(hit, (float) (mob instanceof ServerPlayer ? HealthUnits.CHARACTER : HealthUnits.MOB).vanilla(damage));
        }
    }

    public static Attack normal(ServerPlayer player, PartyConfiguration party, double multiplier) {
        var character = party.selected();
        var stats = party.stats(character);
        return new Attack(player, stats.total(ArtifactStat.ATK), stats.total(ArtifactStat.CRIT_RATE) / 100,
                stats.total(ArtifactStat.CRIT_DMG) / 100, party.levels().level(character),
                multiplier, 0xFFFFFF, stats.total(ArtifactStat.PHYSICAL) / 100);
    }
}
