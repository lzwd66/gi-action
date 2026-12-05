package giaction.party;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

public record CharacterLevels(Map<PartyCharacter, Integer> values) {
    public static final int DEFAULT_LEVEL = 1;
    public static final int MAX_LEVEL = 90;
    public static final CharacterLevels DEFAULT = new CharacterLevels(Map.of());

    public CharacterLevels {
        values = Map.copyOf(values);
    }

    public int level(PartyCharacter character) {
        return Mth.clamp(values.getOrDefault(character, DEFAULT_LEVEL), 0, MAX_LEVEL);
    }

    public boolean owns(PartyCharacter character) {
        return level(character) > 0;
    }

    PartyCharacter firstOwned() {
        return Arrays.stream(PartyCharacter.values()).filter(this::owns).findFirst().orElse(null);
    }

    static CharacterLevels load(CompoundTag tag) {
        Map<PartyCharacter, Integer> values = new EnumMap<>(PartyCharacter.class);
        for (PartyCharacter character : PartyCharacter.values()) {
            if (tag.contains(character.id(), Tag.TAG_INT)) {
                values.put(character, Mth.clamp(tag.getInt(character.id()), 0, MAX_LEVEL));
            }
        }
        return new CharacterLevels(values);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        for (PartyCharacter character : PartyCharacter.values()) {
            tag.putInt(character.id(), level(character));
        }
        return tag;
    }
}
