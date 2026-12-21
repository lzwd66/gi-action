package giaction.party;

import giaction.artifact.ArtifactStat;
import giaction.character.traveler_light.TravelerCombat;
import giaction.element.Element;
import giaction.element.ElementCombat;
import giaction.element.ReactionDamage;
import giaction.world.DamageAttribute;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/** Resolve equipment, then ATK, then conversions. Never feed derived damage back into ATK. */
public final class CombatPanel {
    private CombatPanel() {}

    private static void put(CompoundTag out, String key, double value) {
        if (value != 0) out.putDouble(key, value);
    }

    public static double attack(ServerPlayer p, PartyConfiguration party, PartyCharacter c) {
        var effects = new CompoundTag();
        put(effects, ArtifactStat.ATK_PERCENT.name(), TravelerCombat.attackPercent(p, c));
        return party.stats(c, effects).total(ArtifactStat.ATK);
    }

    public static CharacterStats stats(ServerPlayer p, PartyConfiguration party, PartyCharacter c) {
        if (!party.members().contains(c)) return party.stats(c);
        return party.stats(c, effects(p, party, c, shared(p)));
    }

    public static CompoundTag snapshot(ServerPlayer p) {
        var party = ServerParty.combatParty(p);
        var shared = shared(p);
        var panel = new CompoundTag();
        for (var c : party.members()) panel.put(c.id(), effects(p, party, c, shared.copy()));
        return panel;
    }

    private static CompoundTag shared(ServerPlayer p) {
        var out = new CompoundTag();
        double all = ElementCombat.bonus(p);
        for (var type : DamageAttribute.values()) {
            var buffs = TravelerCombat.buffs(p, type);
            put(out, "crit." + type.name(), buffs.critical());
            put(out, "elevation." + type.name(), buffs.elevation());
            if (type == DamageAttribute.LIGHT) {
                put(out, "light", buffs.bonus());
                continue;
            }
            put(out, type.name(), 100 * (all + buffs.bonus()));
        }
        return out;
    }

    private static CompoundTag effects(ServerPlayer p, PartyConfiguration party, PartyCharacter c, CompoundTag out) {
        put(out, ArtifactStat.ATK_PERCENT.name(), TravelerCombat.attackPercent(p, c));
        if (c == PartyCharacter.TRAVELER_LIGHT) {
            double atk = party.stats(c, out).total(ArtifactStat.ATK);
            put(out, ArtifactStat.ELEMENTAL_MASTERY.name(), TravelerCombat.masteryBonus(p, c, atk));
        }
        addResistances(p, party, c, out);
        addTriggeredSetBonuses(p, party, c, out);
        return out;
    }

    private static void addTriggeredSetBonuses(ServerPlayer p, PartyConfiguration party, PartyCharacter c,
                                               CompoundTag effects) {
        // Reserved for active set effects. Keep these out of the artifact affix subtotal.
    }

    // Incoming hits do not need outgoing bonuses or ATK-to-mastery conversions.
    public static CharacterStats defense(ServerPlayer p, PartyConfiguration party, PartyCharacter c) {
        if (!giaction.movement.ActionMotion.of(p).giaction$active()) return party.stats(c);
        var out = new CompoundTag();
        addResistances(p, party, c, out);
        addTriggeredSetBonuses(p, party, c, out);
        return party.stats(c, out);
    }

    private static void addResistances(ServerPlayer p, PartyConfiguration party, PartyCharacter c, CompoundTag out) {
        for (var type : DamageAttribute.values()) {
            if (type == DamageAttribute.LIGHT) continue;
            double resistance = Element.of(c).wave() && type.element() == Element.of(c) ? .2 : 0;
            if (party.selected() == c) resistance += ReactionDamage.environmentResistance(p, type.element());
            put(out, "res." + type.name(), resistance);
        }
    }
}
