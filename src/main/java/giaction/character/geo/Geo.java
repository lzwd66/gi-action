package giaction.character.geo;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Geo implements CharacterKit {
    @Override public int color() { return 0xFFFAB632; }
    @Override public Type weaponType() { return Type.POLEARM; }
}
