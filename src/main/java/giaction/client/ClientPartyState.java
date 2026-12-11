package giaction.client;

import giaction.party.PartyCharacter;
import giaction.party.PartyConfiguration;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class ClientPartyState {
    private static final Map<UUID, ResourceLocation> SKINS = new HashMap<>();

    private ClientPartyState() {}

    public static void receive(PartyConfiguration party) {
        ActionMode.updateParty(party);
    }

    public static void receiveCharacterBalance(int funds, int experience) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof ActionCharacterScreen screen) {
            screen.receiveBalance(funds, experience);
        }
    }

    public static void receiveWeaponBalance(int requestId, int ore, int funds, ItemStack result) {
        var screen = net.minecraft.client.Minecraft.getInstance().screen;
        if (screen instanceof ActionWeaponScreen weapon) {
            weapon.receiveBalance(requestId, ore, funds, result);
        } else if (screen instanceof ActionCharacterScreen character) {
            character.receiveWeaponSwitch(requestId, result);
        }
    }

    public static void receiveArtifactResult(int requestId, int returnedSlot) {
        if (net.minecraft.client.Minecraft.getInstance().screen instanceof ActionCharacterScreen screen) {
            screen.receiveArtifactResult(requestId, returnedSlot);
        }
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
