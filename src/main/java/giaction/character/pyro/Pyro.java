package giaction.character.pyro;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Pyro implements CharacterKit {
    @Override public int color() { return 0xFFEF7938; }
    @Override public Type weaponType() { return Type.CLAYMORE; }
}
