package giaction.party;

import giaction.weapon.WeaponProgress;

import java.util.ArrayList;
import java.util.List;

public record PartyConfiguration(List<PartyCharacter> members, PartyCharacter selected, CharacterLevels levels,
                                 CharacterWeapons weapons, CharacterArtifacts artifacts) {
    public static final int CAPACITY = 4;
    public static final long SWITCH_COOLDOWN_MS = 1000;
    public static final PartyConfiguration DEFAULT =
            new PartyConfiguration(List.of(PartyCharacter.TRAVELER), PartyCharacter.TRAVELER, CharacterLevels.DEFAULT);

    public PartyConfiguration {
        members = List.copyOf(members);
        if (members.size() > CAPACITY || (selected == null ? !members.isEmpty() : !members.contains(selected))
                || members.stream().distinct().count() != members.size() || members.stream().anyMatch(c -> !levels.owns(c))) {
            throw new IllegalArgumentException("Invalid party");
        }
    }

    public PartyConfiguration(List<PartyCharacter> members, PartyCharacter selected, CharacterLevels levels) {
        this(members, selected, levels, CharacterWeapons.DEFAULT, CharacterArtifacts.EMPTY);
    }

    public PartyConfiguration(List<PartyCharacter> members, PartyCharacter selected, CharacterLevels levels,
                              CharacterWeapons weapons) {
        this(members, selected, levels, weapons, CharacterArtifacts.EMPTY);
    }

    public CharacterStats stats(PartyCharacter character) {
        return new CharacterStats(levels.progress(character), WeaponProgress.of(weapons.weapon(character)),
                artifacts.bonuses(character));
    }

    PartyConfiguration select(int slot) {
        if (slot < 0 || slot >= members.size() || selected == members.get(slot)) {
            return this;
        }
        return new PartyConfiguration(members, members.get(slot), levels, weapons, artifacts);
    }

    PartyConfiguration edit(int slot, PartyCharacter choice) {
        if (slot < 0 || slot >= CAPACITY || choice == null || !levels.owns(choice)) {
            return this;
        }
        PartyCharacter previous = slot < members.size() ? members.get(slot) : null;
        List<PartyCharacter> updated = new ArrayList<>(members);
        PartyCharacter active = selected;
        if (previous == choice) {
            if (members.size() == 1) {
                return this;
            }
            updated.remove(slot);
            if (selected == previous) {
                active = updated.get(0);
            }
        } else if (members.contains(choice)) {
            return this;
        } else if (previous == null) {
            updated.add(choice);
            if (selected == null) {
                active = choice;
            }
        } else {
            updated.set(slot, choice);
            if (selected == previous) {
                active = choice;
            }
        }
        return new PartyConfiguration(updated, active, levels, weapons, artifacts);
    }
}
