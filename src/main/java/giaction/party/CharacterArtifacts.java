package giaction.party;

import giaction.artifact.ArtifactItem;
import giaction.artifact.ArtifactSlot;
import giaction.artifact.ArtifactStat;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

public final class CharacterArtifacts {
    public static final int UNEQUIP = -1;
    static final CharacterArtifacts EMPTY = new CharacterArtifacts(new CompoundTag());
    private final EnumMap<PartyCharacter, EnumMap<ArtifactSlot, ItemStack>> equipment;

    CharacterArtifacts(CompoundTag tag) {
        equipment = new EnumMap<>(PartyCharacter.class);
        for (PartyCharacter character : PartyCharacter.values()) {
            CompoundTag saved = tag.getCompound(character.id());
            if (saved.isEmpty()) {
                continue;
            }
            var slots = new EnumMap<ArtifactSlot, ItemStack>(ArtifactSlot.class);
            for (ArtifactSlot slot : ArtifactSlot.values()) {
                if (saved.contains(key(slot), CompoundTag.TAG_COMPOUND)) {
                    ItemStack item = ItemStack.of(saved.getCompound(key(slot)));
                    if (accepts(slot, item)) {
                        slots.put(slot, item);
                    }
                }
            }
            if (!slots.isEmpty()) {
                equipment.put(character, slots);
            }
        }
    }

    private CharacterArtifacts(EnumMap<PartyCharacter, EnumMap<ArtifactSlot, ItemStack>> equipment) {
        this.equipment = equipment;
    }

    private Map<ArtifactSlot, ItemStack> slots(PartyCharacter character) {
        var slots = equipment.get(character);
        return slots == null ? Map.of() : slots;
    }

    public ItemStack artifact(PartyCharacter character, ArtifactSlot slot) {
        return slots(character).getOrDefault(slot, ItemStack.EMPTY).copy();
    }

    public static boolean accepts(ArtifactSlot slot, ItemStack stack) {
        return stack.getCount() == 1 && stack.getItem() instanceof ArtifactItem artifact && artifact.slot() == slot;
    }

    CharacterArtifacts with(PartyCharacter character, ArtifactSlot slot, ItemStack stack) {
        var changed = new EnumMap<>(equipment);
        var slots = new EnumMap<ArtifactSlot, ItemStack>(ArtifactSlot.class);
        slots.putAll(slots(character));
        if (stack.isEmpty()) {
            slots.remove(slot);
        } else {
            slots.put(slot, stack.copy());
        }
        if (slots.isEmpty()) {
            changed.remove(character);
        } else {
            changed.put(character, slots);
        }
        return new CharacterArtifacts(changed);
    }

    public Bonuses bonuses(PartyCharacter character) {
        var totals = new EnumMap<ArtifactStat, Double>(ArtifactStat.class);
        for (ItemStack stack : slots(character).values()) {
            var data = ((ArtifactItem) stack.getItem()).data(stack);
            if (data != null) {
                totals.merge(data.main(), data.mainValue(), Double::sum);
                for (var stat : data.substats().subList(0, data.unlocked())) {
                    totals.merge(stat.stat(), stat.value(), Double::sum);
                }
            }
        }
        return new Bonuses(totals);
    }

    /** Reserved for unconditional set modifiers, including when the wearer is outside the party. */
    public Bonuses passiveSetBonuses(PartyCharacter character) {
        return NO_SET_BONUSES;
    }

    private static final Bonuses NO_SET_BONUSES = new Bonuses(Map.of());

    public List<SetCount> sets(PartyCharacter character) {
        var sets = new TreeMap<Integer, SetCount>();
        for (ItemStack stack : slots(character).values()) {
            var item = (ArtifactItem) stack.getItem();
            sets.compute(item.setId(), (id, current) -> new SetCount(item, current == null ? 1 : current.pieces() + 1));
        }
        return List.copyOf(sets.values());
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        equipment.forEach((character, slots) -> {
            var saved = new CompoundTag();
            slots.forEach((slot, stack) -> saved.put(key(slot), stack.save(new CompoundTag())));
            tag.put(character.id(), saved);
        });
        return tag;
    }

    private static String key(ArtifactSlot slot) {
        return slot.name().toLowerCase(Locale.ROOT);
    }

    public record Bonuses(Map<ArtifactStat, Double> totals) {
        public Bonuses {
            totals = Map.copyOf(totals);
        }

        public double value(ArtifactStat stat) {
            return totals.getOrDefault(stat, 0.0);
        }
    }

    public record SetCount(ArtifactItem item, int pieces) {}
}
