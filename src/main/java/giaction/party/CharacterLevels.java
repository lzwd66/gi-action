package giaction.party;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

public record CharacterLevels(Map<PartyCharacter, CharacterProgress> values) {
    public static final int DEFAULT_LEVEL = 1;
    public static final int MAX_LEVEL = 90;
    private static final CharacterProgress DEFAULT_PROGRESS = new CharacterProgress(DEFAULT_LEVEL, 0, 0);
    public static final CharacterLevels DEFAULT = new CharacterLevels(Map.of());

    public CharacterLevels {
        values = Map.copyOf(values);
    }

    public int level(PartyCharacter character) {
        return progress(character).level();
    }

    public CharacterProgress progress(PartyCharacter character) {
        return values.getOrDefault(character, DEFAULT_PROGRESS);
    }

    CharacterLevels with(PartyCharacter character, CharacterProgress progress) {
        if (progress.equals(progress(character))) {
            return this;
        }
        Map<PartyCharacter, CharacterProgress> updated = new EnumMap<>(PartyCharacter.class);
        updated.putAll(values);
        updated.put(character, progress);
        return new CharacterLevels(updated);
    }

    public boolean owns(PartyCharacter character) {
        return level(character) > 0;
    }

    PartyCharacter firstOwned() {
        return Arrays.stream(PartyCharacter.values()).filter(this::owns).findFirst().orElse(null);
    }

    static CharacterLevels load(CompoundTag tag) {
        Map<PartyCharacter, CharacterProgress> values = new EnumMap<>(PartyCharacter.class);
        CompoundTag progress = tag.getCompound("Progress");
        for (PartyCharacter character : PartyCharacter.values()) {
            if (tag.contains(character.id(), Tag.TAG_INT)) {
                CompoundTag entry = progress.getCompound(character.id());
                values.put(character, new CharacterProgress(tag.getInt(character.id()),
                        entry.getInt("Experience"), entry.getInt("Ascension")));
            }
        }
        return new CharacterLevels(values);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        var progress = new CompoundTag();
        for (PartyCharacter character : PartyCharacter.values()) {
            CharacterProgress value = progress(character);
            tag.putInt(character.id(), value.level());
            var entry = new CompoundTag();
            entry.putInt("Experience", value.experience());
            entry.putInt("Ascension", value.ascension());
            progress.put(character.id(), entry);
        }
        tag.put("Progress", progress);
        return tag;
    }
}
