package giaction.world;

import giaction.character.traveler_light.TravelerCombat;
import giaction.party.PartyCharacter;
import net.minecraft.server.level.ServerPlayer;

import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;

/** One trigger per player, on-field character and direct damage category every ten ticks.
 * All coordinated effects consume the same trigger. Element application has its own ICD. */
public final class CoordinatedAttacks {
    private static final Map<ServerPlayer, EnumMap<PartyCharacter, long[]>> READY = new WeakHashMap<>();
    private static final int CATEGORIES = CharacterHit.Kind.values().length;

    private CoordinatedAttacks() {}

    static void trigger(ServerPlayer player, PartyCharacter character, CharacterHit.Kind kind) {
        if (kind == CharacterHit.Kind.COORDINATED) return;
        long now = player.level().getGameTime();
        var party = READY.computeIfAbsent(player, ignored -> new EnumMap<>(PartyCharacter.class));
        var ready = party.computeIfAbsent(character, ignored -> new long[CATEGORIES]);
        if (now < ready[kind.ordinal()]) return;
        ready[kind.ordinal()] = now + 10;
        TravelerCombat.coordinate(player);
    }

    public static void reset(ServerPlayer player) {
        READY.remove(player);
    }
}
