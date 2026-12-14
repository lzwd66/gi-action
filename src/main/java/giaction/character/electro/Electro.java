package giaction.character.electro;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Electro implements CharacterKit {
    @Override public int color() { return 0xFFAF8EC1; }
    @Override public Type weaponType() { return Type.SWORD; }
}
