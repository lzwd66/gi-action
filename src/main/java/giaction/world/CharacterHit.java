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

    private CharacterHit(ServerPlayer player, boolean critical, Vec3 point, int color) {
        super(player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(STRIKE), player);
        this.critical = critical;
        this.point = point;
        this.color = color;
    }

    public static boolean wave(ServerPlayer player, PartyConfiguration party, LivingEntity mob, Element element,
                               double scale, double units, double bonus) {
        var character = party.selected();
        var stats = party.stats(character);
        var crit = player.getRandom().nextDouble() < stats.total(ArtifactStat.CRIT_RATE) / 100;
        var point = mob.getBoundingBox().getCenter();
        var hit = new CharacterHit(player, crit, point, element.color());
        var reaction = Reactions.apply(mob, element, units, ReactionDamage.Origin.player(player, party));
        double em = stats.total(ArtifactStat.ELEMENTAL_MASTERY);
        double amp = Reactions.amplification(reaction, em);
        double defense = ReactionDamage.defense(mob,
                party.levels().level(character));
        double damage = DamageFormula.damage(stats.total(ArtifactStat.ATK), scale,
                1 + bonus + stats.total(ArtifactStat.valueOf(element.name())) / 100,
                crit, stats.total(ArtifactStat.CRIT_DMG) / 100, ReactionDamage.resistance(mob, element), defense, 0, amp);
        if (mob instanceof net.minecraft.world.entity.decoration.ArmorStand) return true;
        return mob.hurt(hit, (float) (mob instanceof ServerPlayer ? HealthUnits.CHARACTER : HealthUnits.MOB).vanilla(damage));
    }

    public record Attack(ServerPlayer player, double power, double rate, double critDamage,
                         int level, double multiplier, int color, double physical) {
        public void hit(LivingEntity mob, Vec3 point) {
            boolean crit = player.getRandom().nextDouble() < rate;
            double defense = ReactionDamage.defense(mob, level);
            double damage = DamageFormula.damage(power, multiplier, 1 + ElementCombat.bonus(player) + physical, crit, critDamage, ReactionDamage.resistance(mob, Element.NEUTRAL), defense, 0);
            mob.hurt(new CharacterHit(player, crit, point, color), (float) (mob instanceof ServerPlayer ? HealthUnits.CHARACTER : HealthUnits.MOB).vanilla(damage));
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
