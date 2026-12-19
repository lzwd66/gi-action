package giaction.world;

import giaction.GIAction;
import giaction.character.traveler_light.TravelerCombat;
import giaction.party.PartyCharacter;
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
    public enum Kind { NORMAL, CHARGED, PLUNGE, SKILL, BURST, COORDINATED }

    final boolean critical;
    final Vec3 point;
    public final DamageAttribute attribute;

    private CharacterHit(ServerPlayer player, boolean critical, Vec3 point, DamageAttribute attribute) {
        super(player.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(STRIKE), player);
        this.critical = critical;
        this.point = point;
        this.attribute = attribute;
    }

    public static boolean wave(ServerPlayer player, PartyConfiguration party, LivingEntity mob, Element element,
                               double scale, ElementApplication application, double bonus, boolean burst) {
        return strike(player, party, party.selected(), mob, mob.getBoundingBox().getCenter(), DamageAttribute.from(element),
                scale, 0, application, bonus, null, burst ? Kind.BURST : Kind.SKILL);
    }

    public static boolean strike(ServerPlayer player, PartyConfiguration party, PartyCharacter character,
                                 LivingEntity mob, Vec3 point, DamageAttribute attribute, double scale,
                                 double emScale, ElementApplication application, double bonus, ReactionDamage.Origin origin, Kind kind) {
        var stats = party.stats(character);
        double power = TravelerCombat.attack(player, character, stats);
        int level = party.levels().level(character);
        if (origin == null) origin = new ReactionDamage.Origin(player.getUUID(), character.id(), level,
                TravelerCombat.mastery(player, character, stats));
        var element = attribute.element();
        var buffs = TravelerCombat.buffs(player, attribute);
        double res = attribute.resistance(mob);
        double increase = attribute.bonus(stats, type -> type == attribute ? buffs.bonus() :
                TravelerCombat.buffs(player,type).bonus());
        boolean crit = player.getRandom().nextDouble() < stats.total(ArtifactStat.CRIT_RATE)/100;
        var hit = new CharacterHit(player,crit,point,attribute);
        var reaction = application.apply(mob, element, origin);
        if (mob instanceof net.minecraft.world.entity.decoration.ArmorStand) return true;
        double base = power*scale + origin.mastery()*emScale;
        double amp = Reactions.amplification(reaction,origin.mastery());
        double extra = ReactionDamage.additive(reaction,origin);
        double defense = ReactionDamage.defense(mob,level);
        double critDamage = stats.total(ArtifactStat.CRIT_DMG)/100 + buffs.critical();
        double factor = Math.max(0,1+bonus+increase);
        var trace = DamageDebug.begin(mob,hit);
        if (trace!=null) {
            if (emScale!=0) trace.base("mixed",base);
            else { trace.base("attack",power); trace.factor("talent",scale); }
            trace.reactions(reaction,origin.mastery(),extra,amp);
            if (factor!=1) trace.factor("bonus",factor);
            if (crit) trace.factor("crit",1+critDamage);
            trace.factor("defense",defense);
            trace.factor("resistance",DamageFormula.resistance(res));
            if (buffs.elevation()!=0) trace.factor("elevation",1+buffs.elevation());
        }
        double amount = DamageFormula.damage(base+extra,1,factor,crit,critDamage,res,defense,buffs.elevation(),amp);
        var unitsOfHealth = mob instanceof ServerPlayer ? HealthUnits.CHARACTER : HealthUnits.MOB;
        boolean dealt = mob.hurt(hit,(float)unitsOfHealth.vanilla(amount));
        if (dealt && amount > 0 && party.selected() == character)
            CoordinatedAttacks.trigger(player, character, kind);
        return dealt;
    }

    public record Attack(ServerPlayer player, PartyConfiguration party, double multiplier, Element element, Kind kind) {
        public void hit(LivingEntity mob, Vec3 point) {
            strike(player,party,party.selected(),mob,point,DamageAttribute.from(element),multiplier,0,
                    new ElementApplication("charged",1),ElementCombat.bonus(player),null,kind);
        }
    }
}
