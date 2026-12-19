package giaction.attack.sword_common_1;

import giaction.party.ServerParty;
import giaction.world.CharacterHit;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.IntPredicate;

/** Bind a character's stamina cost and talent scaling to this sword moveset. */
public record SwordCommon1(int chargedStamina, Scaling scaling) {
    @FunctionalInterface
    public interface Scaling {
        double multiplier(SwordStage stage, int rank, boolean secondOrHigh);
    }

    public SwordStage resolve(SwordStage previous, SwordStage.Input input, IntPredicate spendIfAvailable) {
        if (input == SwordStage.Input.HOLD && spendIfAvailable.test(chargedStamina)) return SwordStage.CHARGED;
        return previous.nextHit();
    }

    static CharacterHit.Attack attack(ServerPlayer player, SwordStage stage, boolean secondOrHigh) {
        var party = ServerParty.combatParty(player);
        var character = party.selected();
        var kit = character.kit();
        int rank = party.levels().effectiveTalent(character, kit.normal());
        double multiplier = kit.swordCommon1().scaling.multiplier(stage, rank, secondOrHigh);
        var element = stage == SwordStage.CHARGED
                ? giaction.character.traveler_light.TravelerCombat.infusion(player, secondOrHigh)
                : giaction.element.Element.NEUTRAL;
        var kind = switch (stage) {
            case CHARGED -> CharacterHit.Kind.CHARGED;
            case PLUNGE, IMPACT -> CharacterHit.Kind.PLUNGE;
            default -> CharacterHit.Kind.NORMAL;
        };
        return new CharacterHit.Attack(player, party, multiplier, element, kind);
    }
}
