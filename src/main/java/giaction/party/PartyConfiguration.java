package giaction.party;

import java.util.ArrayList;
import java.util.List;

public record PartyConfiguration(List<PartyCharacter> members, PartyCharacter selected) {
    public static final int CAPACITY = 4;
    public static final long SWITCH_COOLDOWN_MS = 1000;
    public static final PartyConfiguration DEFAULT =
            new PartyConfiguration(List.of(PartyCharacter.TRAVELER), PartyCharacter.TRAVELER);

    public PartyConfiguration {
        members = List.copyOf(members);
        if (members.isEmpty() || members.size() > CAPACITY || !members.contains(selected)
                || members.stream().distinct().count() != members.size()) {
            throw new IllegalArgumentException("Invalid party");
        }
    }

    PartyConfiguration select(int slot) {
        if (slot < 0 || slot >= members.size() || selected == members.get(slot)) {
            return this;
        }
        return new PartyConfiguration(members, members.get(slot));
    }

    PartyConfiguration edit(int slot, PartyCharacter choice) {
        if (slot < 0 || slot >= CAPACITY || choice == null) {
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
        } else {
            updated.set(slot, choice);
            if (selected == previous) {
                active = choice;
            }
        }
        return new PartyConfiguration(updated, active);
    }
}
