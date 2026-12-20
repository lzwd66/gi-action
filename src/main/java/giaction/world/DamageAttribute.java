package giaction.world;

import giaction.artifact.ArtifactStat;
import giaction.element.Element;
import giaction.element.ElementGauge;
import giaction.element.ReactionDamage;
import giaction.party.CharacterStats;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;

import java.util.Locale;

/** Damage identity is independent of application, particle affinity and presentation. */
public enum DamageAttribute {
    PHYSICAL(Element.NEUTRAL, ArtifactStat.PHYSICAL),
    PYRO(Element.PYRO, ArtifactStat.PYRO),
    HYDRO(Element.HYDRO, ArtifactStat.HYDRO),
    ELECTRO(Element.ELECTRO, ArtifactStat.ELECTRO),
    CRYO(Element.CRYO, ArtifactStat.CRYO),
    ANEMO(Element.ANEMO, ArtifactStat.ANEMO),
    DENDRO(Element.DENDRO, ArtifactStat.DENDRO),
    GEO(Element.GEO, ArtifactStat.GEO),
    LIGHT(Element.NEUTRAL, null);

    private static final DamageAttribute[] ORDINARY = {PHYSICAL,PYRO,HYDRO,ELECTRO,CRYO,ANEMO,DENDRO,GEO};
    private final Element element;
    private final ArtifactStat stat;
    private final String key = name().toLowerCase(Locale.ROOT);

    DamageAttribute(Element element, ArtifactStat stat) {
        this.element = element;
        this.stat = stat;
    }

    public Element element() { return element; }
    // The existing hit packet carries only ARGB. Reserve near-white for Light, keeping physical pure white.
    public int numberColor() { return this == LIGHT ? 0xFFFFFFFE : element.color(); }

    public static DamageAttribute from(Element element) {
        return element == Element.NEUTRAL ? PHYSICAL : valueOf(element.name());
    }

    public static DamageAttribute of(DamageSource source) {
        if (source instanceof CharacterHit hit) return hit.attribute;
        if (source instanceof ReactionDamage hit) return hit.attribute;
        if (source.is(DamageTypeTags.IS_FIRE)) return PYRO;
        if (source.is(DamageTypes.LIGHTNING_BOLT)) return ELECTRO;
        if (source.is(DamageTypes.FREEZE)) return CRYO;
        if (source.is(DamageTypes.DROWN)) return HYDRO;
        return PHYSICAL;
    }

    public static int numberColor(DamageSource source) {
        if (source instanceof ReactionDamage hit && hit.reaction == ElementGauge.Reaction.OVERLOADED)
            return DamageNumbers.OVERLOAD_COLOR;
        return of(source).numberColor();
    }

    public static String markup(DamageSource source) {
        if (source instanceof ReactionDamage hit && hit.reaction == ElementGauge.Reaction.OVERLOADED)
            return "overloaded";
        return of(source).key;
    }

    public Component title() { return Component.translatable("gui.giaction.character.element."+key); }

    public double resistance(LivingEntity target) {
        if (this != LIGHT) return ReactionDamage.resistance(target,element);
        double min = Double.POSITIVE_INFINITY;
        for (var candidate : ORDINARY) min = Math.min(min,candidate.resistance(target));
        return min;
    }

    public double bonus(CharacterStats stats, java.util.function.ToDoubleFunction<DamageAttribute> buffs) {
        if (this != LIGHT) return stats.total(stat)/100 + buffs.applyAsDouble(this);
        double max = Double.NEGATIVE_INFINITY;
        for (var candidate : ORDINARY) max = Math.max(max,candidate.bonus(stats,buffs));
        return max + buffs.applyAsDouble(LIGHT);
    }
}
