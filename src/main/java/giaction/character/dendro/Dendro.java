package giaction.character.dendro;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Dendro implements CharacterKit {
    @Override public int color() { return 0xFFA5C83B; }
    @Override public Type weaponType() { return Type.CATALYST; }
}
