package giaction.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

final class ActionKeySettings {
    private static final Logger LOGGER = LogUtils.getLogger();

    private ActionKeySettings() {}

    static void load() {
        Path path = path();
        if (Files.notExists(path)) {
            migrateOptions();
            save();
            KeyMapping.resetMapping();
            return;
        }
        Properties bindings = new Properties();
        try (var stream = Files.newInputStream(path)) {
            bindings.load(stream);
            for (KeyMapping mapping : ActionKeys.configurable()) {
                apply(mapping, bindings.getProperty(mapping.getName()));
            }
            KeyMapping.resetMapping();
        } catch (IOException | IllegalArgumentException exception) {
            LOGGER.warn("Could not load GI Action key bindings", exception);
        }
    }

    static boolean set(KeyMapping mapping, KeyModifier modifier, InputConstants.Key key) {
        InputConstants.Key oldKey = mapping.getKey();
        KeyModifier oldModifier = mapping.getKeyModifier();
        mapping.setKeyModifierAndCode(modifier, key);
        if (save()) {
            mapping.setDown(false);
            while (mapping.consumeClick()) {
                // Discard input queued before the binding was changed.
            }
            KeyMapping.resetMapping();
            return true;
        }
        mapping.setKeyModifierAndCode(oldModifier, oldKey);
        KeyMapping.resetMapping();
        return false;
    }

    private static void migrateOptions() {
        Path options = FMLPaths.GAMEDIR.get().resolve("options.txt");
        if (!Files.isRegularFile(options)) {
            return;
        }
        try {
            Map<String, String> oldBindings = new HashMap<>();
            for (String line : Files.readAllLines(options)) {
                int separator = line.indexOf(':');
                if (separator > 0 && line.startsWith("key_key.giaction.")) {
                    oldBindings.put(line.substring(4, separator), line.substring(separator + 1));
                }
            }
            for (KeyMapping mapping : ActionKeys.configurable()) {
                apply(mapping, oldBindings.get(mapping.getName()));
            }
        } catch (IOException exception) {
            LOGGER.warn("Could not migrate GI Action key bindings from options.txt", exception);
        }
    }

    private static void apply(KeyMapping mapping, String value) {
        if (value == null) {
            return;
        }
        String[] parts = value.split(":", 2);
        try {
            InputConstants.Key key = InputConstants.getKey(parts[0]);
            KeyModifier modifier = parts.length == 2 ? KeyModifier.valueFromString(parts[1]) : KeyModifier.NONE;
            mapping.setKeyModifierAndCode(modifier, key);
        } catch (IllegalArgumentException exception) {
            LOGGER.warn("Ignoring invalid GI Action key binding for {}: {}", mapping.getName(), value);
        }
    }

    private static boolean save() {
        Properties bindings = new Properties();
        for (KeyMapping mapping : ActionKeys.configurable()) {
            String value = mapping.saveString();
            KeyModifier modifier = mapping.getKeyModifier();
            if (modifier != KeyModifier.NONE) {
                value += ":" + modifier.name();
            }
            bindings.setProperty(mapping.getName(), value);
        }
        Path path = path();
        Path temporary = null;
        try {
            Files.createDirectories(path.getParent());
            temporary = Files.createTempFile(path.getParent(), "giaction-keybindings", ".tmp");
            try (var stream = Files.newOutputStream(temporary)) {
                bindings.store(stream, "GI Action key bindings");
            }
            try {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException exception) {
            LOGGER.warn("Could not save GI Action key bindings", exception);
            return false;
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException exception) {
                    LOGGER.warn("Could not remove temporary GI Action key bindings file", exception);
                }
            }
        }
    }

    private static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve("giaction-keybindings.properties");
    }
}
