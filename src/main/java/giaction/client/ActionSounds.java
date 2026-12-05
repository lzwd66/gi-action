package giaction.client;

import giaction.GIAction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

enum ActionSounds {
    CHARACTER_ALREADY_FOREGROUND("character_already_foreground"),
    CHARACTER_SWITCH("character_switch"),
    ELEMENTAL_BURST_NOW_AVAILABLE("elemental_burst_now_available"),
    ESC_MENU_CLOSE("esc_menu_close"),
    ESC_MENU_OPEN("esc_menu_open"),
    PARTY_SETUP_CLOSE("party_setup_close"),
    PARTY_SETUP_OPEN("party_setup_open"),
    TELEPORT("teleport");

    private final SoundEvent event;

    ActionSounds(String id) {
        event = SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(GIAction.MOD_ID, id));
    }

    void play() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(event, 1, 0.7F));
    }
}
