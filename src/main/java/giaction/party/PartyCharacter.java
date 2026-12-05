package giaction.party;

import giaction.GIAction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

public enum PartyCharacter {
    TRAVELER(0xFFF1D39A),
    PYRO(0xFFEF7938),
    HYDRO(0xFF4CC2F1),
    ANEMO(0xFF74C2A8),
    ELECTRO(0xFFAF8EC1),
    CRYO(0xFF9FD6E3),
    DENDRO(0xFFA5C83B),
    GEO(0xFFFAB632);

    private final String id = name().toLowerCase(Locale.ROOT);
    private final int color;
    private final ResourceLocation skin;

    PartyCharacter(int color) {
        this.color = color;
        this.skin = ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, "textures/entity/skins/" + id + ".png");
    }

    public Component displayName() {
        return Component.translatable("gui.giaction.member." + id);
    }

    public int color() {
        return color;
    }

    public ResourceLocation customSkin() {
        return this == TRAVELER ? null : skin;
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
