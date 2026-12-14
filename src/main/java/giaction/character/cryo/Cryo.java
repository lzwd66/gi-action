package giaction.character.cryo;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Cryo implements CharacterKit {
    @Override public int color() { return 0xFF9FD6E3; }
    @Override public Type weaponType() { return Type.BOW; }
}
