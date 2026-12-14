package giaction.party;

import giaction.character.Talent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

public record CharacterLevels(Map<PartyCharacter, CharacterProgress> values,
                              Map<PartyCharacter, Map<Talent, Integer>> talents,
                              Map<PartyCharacter, Constellation> stars, int masterless) {
    public static final int DEFAULT_LEVEL = 1;
    public static final int MAX_LEVEL = 100;
    private static final CharacterProgress DEFAULT_PROGRESS = new CharacterProgress(DEFAULT_LEVEL, 0, 0);
    public static final CharacterLevels DEFAULT = new CharacterLevels(Map.of(), Map.of(), Map.of(), 0);

    public CharacterLevels {
        values = Map.copyOf(values);
        stars = Map.copyOf(stars);
        masterless = Math.max(0, masterless);
        var copy = new EnumMap<PartyCharacter, Map<Talent, Integer>>(PartyCharacter.class);
        talents.forEach((character, levels) -> copy.put(character, Map.copyOf(levels)));
        talents = Map.copyOf(copy);
    }

    public Constellation constellation(PartyCharacter character) {
        return owns(character) ? stars.getOrDefault(character, Constellation.EMPTY) : Constellation.LOCKED;
    }

    private CharacterLevels replace(PartyCharacter character, Constellation state) {
        var next = new EnumMap<PartyCharacter, Constellation>(PartyCharacter.class);
        next.putAll(stars);
        next.put(character, state);
        return new CharacterLevels(values, talents, next, masterless);
    }

    CharacterLevels collect(PartyCharacter character, int count) {
        if (count <= 0) return this;
        if (character == null) return addMasterless(count);
        var levels = this;
        if (!owns(character)) {
            levels = with(character, DEFAULT_PROGRESS).replace(character, Constellation.EMPTY);
            count--;
        }
        var current = levels.constellation(character);
        int received = Math.min(count, 6 - current.obtained());
        if (received > 0) levels = levels.replace(character, new Constellation(current.lit(), current.obtained() + received));
        return character.kit().rarity() == 5 ? levels.addMasterless(count - received) : levels;
    }

    private CharacterLevels addMasterless(int count) {
        return count == 0 ? this : new CharacterLevels(values, talents, stars,
                (int) Math.min(Integer.MAX_VALUE, (long) masterless + count));
    }

    CharacterLevels transcend(PartyCharacter character) {
        var progress = progress(character);
        int cost = progress.stellaCost();
        if (cost == 0 || masterless < cost) return this;
        return addMasterless(-cost).with(character, progress.ascend());
    }

    CharacterLevels activate(PartyCharacter character, int number) {
        var current = constellation(character);
        return current.canLight(number) ? replace(character, new Constellation(number, current.obtained())) : this;
    }

    public int effectiveTalent(PartyCharacter character, Talent talent) {
        int bonus = character.kit().talentBonus(talent, constellation(character).lit());
        return Math.min(15, talent(character, talent) + bonus);
    }

    public int talent(PartyCharacter character, Talent talent) {
        return talents.getOrDefault(character, Map.of()).getOrDefault(talent, 1);
    }

    CharacterLevels upgrade(PartyCharacter character, Talent talent) {
        var levels = new HashMap<Talent, Integer>();
        levels.putAll(talents.getOrDefault(character, Map.of()));
        levels.put(talent, talent(character, talent) + 1);
        var updated = new EnumMap<PartyCharacter, Map<Talent, Integer>>(PartyCharacter.class);
        updated.putAll(talents);
        updated.put(character, levels);
        return new CharacterLevels(values, updated, stars, masterless);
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
        return new CharacterLevels(updated, talents, stars, masterless);
    }

    public boolean owns(PartyCharacter character) {
        return level(character) > 0;
    }

    PartyCharacter firstOwned() {
        return Arrays.stream(PartyCharacter.values()).filter(this::owns).findFirst().orElse(null);
    }

    static CharacterLevels load(CompoundTag tag) {
        Map<PartyCharacter, CharacterProgress> values = new EnumMap<>(PartyCharacter.class);
        var talents = new EnumMap<PartyCharacter, Map<Talent, Integer>>(PartyCharacter.class);
        var stars = new EnumMap<PartyCharacter, Constellation>(PartyCharacter.class);
        CompoundTag progress = tag.getCompound("Progress");
        for (PartyCharacter character : PartyCharacter.values()) {
            if (tag.contains(character.id(), Tag.TAG_INT)) {
                CompoundTag entry = progress.getCompound(character.id());
                if (tag.getInt(character.id()) > 0) {
                    stars.put(character, new Constellation(entry.getInt("Lit"), Math.max(0, entry.getInt("Obtained"))));
                }
                if (!character.kit().talents().isEmpty()) {
                    var saved = entry.getCompound("Talents");
                    var learned = new HashMap<Talent, Integer>();
                    for (var talent : character.kit().talents()) {
                        if (!talent.upgradable()) continue;
                        learned.put(talent, Math.max(1, Math.min(Talent.MAX, saved.getInt(talent.id()))));
                    }
                    talents.put(character, learned);
                }
                values.put(character, new CharacterProgress(tag.getInt(character.id()),
                        entry.getInt("Experience"), entry.getInt("Ascension")));
            }
        }
        return new CharacterLevels(values, talents, stars, tag.getInt("Masterless"));
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        var progress = new CompoundTag();
        for (PartyCharacter character : PartyCharacter.values()) {
            CharacterProgress value = progress(character);
            tag.putInt(character.id(), value.level());
            var entry = new CompoundTag();
            entry.putInt("Lit", constellation(character).lit());
            entry.putInt("Obtained", constellation(character).obtained());
            entry.putInt("Experience", value.experience());
            entry.putInt("Ascension", value.ascension());
            if (talents.containsKey(character)) {
                var learned = new CompoundTag();
                talents.get(character).forEach((talent, level) -> learned.putInt(talent.id(), level));
                entry.put("Talents", learned);
            }
            progress.put(character.id(), entry);
        }
        tag.putInt("Masterless", masterless);
        tag.put("Progress", progress);
        return tag;
    }
}
