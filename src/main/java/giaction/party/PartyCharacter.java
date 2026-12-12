package giaction.party;

import giaction.GIAction;
import giaction.weapon.WeaponDefinition.Type;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

public enum PartyCharacter {
    TRAVELER_LIGHT(0xFFF1D39A, Type.SWORD),
    PYRO(0xFFEF7938, Type.CLAYMORE),
    HYDRO(0xFF4CC2F1, Type.SWORD),
    ANEMO(0xFF74C2A8, Type.BOW),
    ELECTRO(0xFFAF8EC1, Type.SWORD),
    CRYO(0xFF9FD6E3, Type.BOW),
    DENDRO(0xFFA5C83B, Type.CATALYST),
    GEO(0xFFFAB632, Type.POLEARM);

    private final String id = name().toLowerCase(Locale.ROOT);
    private final int color;
    private final ResourceLocation skin;
    private final Type weaponType;

    PartyCharacter(int color, Type weaponType) {
        this.color = color;
        this.weaponType = weaponType;
        this.skin = ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "textures/entity/skins/" + id + ".png");
    }

    public Component displayName(String playerName) {
        if (this == TRAVELER_LIGHT) {
            return Component.literal(playerName);
        }
        return Component.translatable("gui.giaction.member." + id);
    }

    public int color() {
        return color;
    }

    public Type weaponType() {
        return weaponType;
    }

    public ResourceLocation customSkin() {
        return this == TRAVELER_LIGHT ? null : skin;
    }

    String id() {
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
