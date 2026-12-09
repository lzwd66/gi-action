package giaction.party;

import giaction.weapon.WeaponItem;
import giaction.weapon.Weapons;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

public final class CharacterWeapons {
    public static final int EQUIPPED_SLOT = -1;
    static final CharacterWeapons DEFAULT = new CharacterWeapons(new CompoundTag());
    private final CompoundTag equipment;

    CharacterWeapons(CompoundTag equipment) {
        this.equipment = equipment.copy();
    }

    public ItemStack weapon(PartyCharacter character) {
        if (equipment.contains(character.id(), Tag.TAG_COMPOUND)) {
            ItemStack stored = ItemStack.of(equipment.getCompound(character.id()));
            if (accepts(character, stored)) {
                return stored;
            }
        }
        return Weapons.starter(character.weaponType());
    }

    public static boolean accepts(PartyCharacter character, ItemStack stack) {
        return stack.getCount() == 1 && stack.getItem() instanceof WeaponItem weapon
                && weapon.definition().type() == character.weaponType();
    }

    public static boolean matches(ItemStack current, ItemStack expected) {
        if (!(current.getItem() instanceof WeaponItem item) || !expected.is(item)
                || current.getCount() != expected.getCount()) {
            return false;
        }
        if (ItemStack.matches(current, expected)) {
            return true;
        }
        // Inventory sync can omit the default Level and Ascension tags.
        CompoundTag currentTag = current.getTag() == null ? new CompoundTag() : current.getTag().copy();
        CompoundTag expectedTag = expected.getTag() == null ? new CompoundTag() : expected.getTag().copy();
        item.verifyTagAfterLoad(currentTag);
        item.verifyTagAfterLoad(expectedTag);
        return currentTag.equals(expectedTag);
    }

    CharacterWeapons with(PartyCharacter character, ItemStack stack) {
        CompoundTag updated = save();
        updated.put(character.id(), stack.save(new CompoundTag()));
        return new CharacterWeapons(updated);
    }

    CompoundTag save() {
        return equipment.copy();
    }
}
