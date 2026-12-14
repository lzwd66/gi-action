package giaction.party;

import giaction.GIAction;
import giaction.character.CharacterKit;
import giaction.character.anemo.Anemo;
import giaction.character.cryo.Cryo;
import giaction.character.dendro.Dendro;
import giaction.character.electro.Electro;
import giaction.character.geo.Geo;
import giaction.character.hydro.Hydro;
import giaction.character.pyro.Pyro;
import giaction.character.traveler_light.TravelerLight;
import giaction.weapon.WeaponDefinition.Type;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

public enum PartyCharacter {
    TRAVELER_LIGHT(new TravelerLight()),
    PYRO(new Pyro()),
    HYDRO(new Hydro()),
    ANEMO(new Anemo()),
    ELECTRO(new Electro()),
    CRYO(new Cryo()),
    DENDRO(new Dendro()),
    GEO(new Geo());

    private final String id = name().toLowerCase(Locale.ROOT);
    private final CharacterKit kit;
    private final ResourceLocation skin;

    PartyCharacter(CharacterKit kit) {
        this.kit = kit;
        this.skin = ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "textures/characters/" + id + "/skin.png");
    }

    public Component displayName(String playerName) {
        if (this == TRAVELER_LIGHT) {
            return Component.literal(playerName);
        }
        return Component.translatable("gui.giaction.member." + id);
    }

    public CharacterKit kit() { return kit; }

    public int color() {
        return kit.color();
    }

    public Type weaponType() {
        return kit.weaponType();
    }

    public ResourceLocation customSkin() {
        return this == TRAVELER_LIGHT ? null : skin;
    }

    public String id() {
        return id;
    }

    static PartyCharacter fromId(String id) {
        for (PartyCharacter character : values()) {
            if (character.id.equals(id)) {
                return character;
            }
        }
        return null;
    }
}
