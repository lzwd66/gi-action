package giaction.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.IKeyConflictContext;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

final class ActionKeys {
    private static final String CATEGORY = "key.categories.giaction";

    static final IKeyConflictContext MODE = new IKeyConflictContext() {
        @Override
        public boolean isActive() {
            return KeyConflictContext.IN_GAME.isActive() && ActionMode.isActive();
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return other == this || other == KeyConflictContext.IN_GAME;
        }
    };

    static final KeyMapping TOGGLE = key("toggle", KeyConflictContext.IN_GAME, GLFW.GLFW_KEY_G);
    static final KeyMapping CURSOR = key("cursor", MODE, GLFW.GLFW_KEY_UNKNOWN);
    static final KeyMapping PARTY_SETUP = key("party_setup", MODE, GLFW.GLFW_KEY_L);
    static final KeyMapping RELEASE_WALL = key("release_wall", MODE, GLFW.GLFW_KEY_X);
    static final KeyMapping INTERACT = key("interact", new IKeyConflictContext() {
        @Override
        public boolean isActive() {
            return MODE.isActive() && ActionMode.hasHiddenHotbar();
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return other == this || other == MODE || MODE.conflicts(other);
        }
    }, GLFW.GLFW_KEY_F);

    enum Action {
        MENU("menu"),
        CHAT("chat"),
        HOTBAR("hotbar", GLFW.GLFW_KEY_R),
        SKILL("skill", GLFW.GLFW_KEY_E),
        BURST("burst", GLFW.GLFW_KEY_Q),
        CHARACTER("character", GLFW.GLFW_KEY_C),
        INVENTORY("inventory", GLFW.GLFW_KEY_B),
        QUESTS("quests"),
        WISH("wish"),
        JOURNAL("journal"),
        EVENTS("events"),
        WONDERLANDS("wonderlands"),
        PARTY_1("party_1", GLFW.GLFW_KEY_1),
        PARTY_2("party_2", GLFW.GLFW_KEY_2),
        PARTY_3("party_3", GLFW.GLFW_KEY_3),
        PARTY_4("party_4", GLFW.GLFW_KEY_4);

        final String id;
        final KeyMapping key;

        Action(String id) {
            this.id = id;
            this.key = null;
        }

        Action(String id, int button) {
            this.id = id;
            this.key = ActionKeys.key(id, MODE, button);
        }
    }

    static final Action[] PARTY = {Action.PARTY_1, Action.PARTY_2, Action.PARTY_3, Action.PARTY_4};

    private static final List<KeyMapping> CONFIGURABLE = configurableKeys();

    static List<KeyMapping> configurable() {
        return CONFIGURABLE;
    }

    static void register(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
        ActionKeySettings.load();
    }

    private static List<KeyMapping> configurableKeys() {
        List<KeyMapping> keys = new ArrayList<>();
        keys.add(CURSOR);
        keys.add(PARTY_SETUP);
        keys.add(INTERACT);
        keys.add(RELEASE_WALL);
        for (Action action : Action.values()) {
            if (action.key != null) {
                keys.add(action.key);
            }
        }
        return List.copyOf(keys);
    }

    private static KeyMapping key(String id, IKeyConflictContext context, int button) {
        return new KeyMapping("key.giaction." + id, context, InputConstants.Type.KEYSYM, button, CATEGORY);
    }
}
