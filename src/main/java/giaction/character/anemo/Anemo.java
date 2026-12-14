package giaction.character.anemo;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Anemo implements CharacterKit {
    @Override public int color() { return 0xFF74C2A8; }
    @Override public Type weaponType() { return Type.BOW; }
}
