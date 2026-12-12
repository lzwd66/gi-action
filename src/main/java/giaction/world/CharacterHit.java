package giaction.world;

import giaction.GIAction;
import giaction.artifact.ArtifactStat;
import giaction.movement.TravelerAttack;
import giaction.party.LightTalent;
import giaction.party.PartyCharacter;
import giaction.party.ServerParty;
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
    private static final ResourceKey<DamageType> STRIKE = ResourceKey.create(Registries.DAMAGE_TYPE,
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

    public record Attack(ServerPlayer player, double power, double rate, double critDamage,
                         int level, double multiplier, int color) {
        public void hit(LivingEntity mob, Vec3 point) {
            boolean crit = player.getRandom().nextDouble() < rate;
            double defense = DamageFormula.monsterDefense(MobStats.of(mob).giaction$level(), level, 0, 0);
            double damage = DamageFormula.damage(power, multiplier, 1, crit, critDamage, .1, defense, 0);
            mob.hurt(new CharacterHit(player, crit, point, color), (float) HealthUnits.MOB.vanilla(damage));
        }
    }

    public static Attack normal(ServerPlayer player, TravelerAttack stage, boolean secondOrHigh) {
        var party = ServerParty.combatParty(player);
        var character = PartyCharacter.TRAVELER_LIGHT;
        var stats = party.stats(character);
        String key = switch (stage) {
            case HIT_1 -> "hit1";
            case HIT_2 -> "hit2";
            case HIT_3 -> "hit3";
            case HIT_4 -> "hit4";
            case HIT_5 -> "hit5";
            case CHARGED -> "charged";
            case PLUNGE -> "plunge";
            case IMPACT -> "impact";
            default -> throw new IllegalArgumentException(stage.name());
        };
        int rank = party.levels().talent(character, LightTalent.NORMAL);
        return new Attack(player, stats.total(ArtifactStat.ATK), stats.total(ArtifactStat.CRIT_RATE) / 100,
                stats.total(ArtifactStat.CRIT_DMG) / 100, party.levels().level(character),
                LightTalent.NORMAL.multiplier(key, rank, secondOrHigh), 0xFFFFFF);
    }
}
