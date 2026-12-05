package giaction.client;

import giaction.party.PartyCharacter;
import giaction.party.PartyConfiguration;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ClientPartyState {
    private static final Map<UUID, ResourceLocation> SKINS = new HashMap<>();

    private ClientPartyState() {}

    public static void receive(PartyConfiguration party) {
        ActionMode.updateParty(party);
    }

    public static void receiveAppearance(UUID player, PartyCharacter character) {
        ResourceLocation skin = character == null ? null : character.customSkin();
        if (skin == null) {
            SKINS.remove(player);
        } else {
            SKINS.put(player, skin);
        }
    }

    public static ResourceLocation customSkin(UUID player) {
        return SKINS.get(player);
    }

    static void clear() {
        SKINS.clear();
    }
}
