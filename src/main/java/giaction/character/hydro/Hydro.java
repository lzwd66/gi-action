package giaction.character.hydro;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Hydro implements CharacterKit {
    @Override public int color() { return 0xFF4CC2F1; }
    @Override public Type weaponType() { return Type.SWORD; }
}
