package giaction.party;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

public record CharacterLevels(Map<PartyCharacter, CharacterProgress> values,
                              Map<PartyCharacter, Map<LightTalent, Integer>> talents) {
    public static final int DEFAULT_LEVEL = 1;
    public static final int MAX_LEVEL = 90;
    private static final CharacterProgress DEFAULT_PROGRESS = new CharacterProgress(DEFAULT_LEVEL, 0, 0);
    public static final CharacterLevels DEFAULT = new CharacterLevels(Map.of(), Map.of());

    public CharacterLevels {
        values = Map.copyOf(values);
        var copy = new EnumMap<PartyCharacter, Map<LightTalent, Integer>>(PartyCharacter.class);
        talents.forEach((character, levels) -> copy.put(character, Map.copyOf(levels)));
        talents = Map.copyOf(copy);
    }

    public int talent(PartyCharacter character, LightTalent talent) {
        return talents.getOrDefault(character, Map.of()).getOrDefault(talent, 1);
    }

    CharacterLevels upgrade(PartyCharacter character, LightTalent talent) {
        var levels = new EnumMap<LightTalent, Integer>(LightTalent.class);
        levels.putAll(talents.getOrDefault(character, Map.of()));
        levels.put(talent, talent(character, talent) + 1);
        var updated = new EnumMap<PartyCharacter, Map<LightTalent, Integer>>(PartyCharacter.class);
        updated.putAll(talents);
        updated.put(character, levels);
        return new CharacterLevels(values, updated);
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
        return new CharacterLevels(updated, talents);
    }

    public boolean owns(PartyCharacter character) {
        return level(character) > 0;
    }

    PartyCharacter firstOwned() {
        return Arrays.stream(PartyCharacter.values()).filter(this::owns).findFirst().orElse(null);
    }

    static CharacterLevels load(CompoundTag tag) {
        Map<PartyCharacter, CharacterProgress> values = new EnumMap<>(PartyCharacter.class);
        var talents = new EnumMap<PartyCharacter, Map<LightTalent, Integer>>(PartyCharacter.class);
        CompoundTag progress = tag.getCompound("Progress");
        for (PartyCharacter character : PartyCharacter.values()) {
            if (tag.contains(character.id(), Tag.TAG_INT)) {
                CompoundTag entry = progress.getCompound(character.id());
                if (character == PartyCharacter.TRAVELER_LIGHT) {
                    var saved = entry.getCompound("Talents");
                    var learned = new EnumMap<LightTalent, Integer>(LightTalent.class);
                    for (var talent : LightTalent.values()) {
                        if (!talent.upgradable()) continue;
                        learned.put(talent, Math.max(1, Math.min(LightTalent.MAX, saved.getInt(talent.id()))));
                    }
                    talents.put(character, learned);
                }
                values.put(character, new CharacterProgress(tag.getInt(character.id()),
                        entry.getInt("Experience"), entry.getInt("Ascension")));
            }
        }
        return new CharacterLevels(values, talents);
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
            if (talents.containsKey(character)) {
                var learned = new CompoundTag();
                talents.get(character).forEach((talent, level) -> learned.putInt(talent.id(), level));
                entry.put("Talents", learned);
            }
            progress.put(character.id(), entry);
        }
        tag.put("Progress", progress);
        return tag;
    }
}
