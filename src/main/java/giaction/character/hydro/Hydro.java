package giaction.character.hydro;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Hydro implements CharacterKit {
    private final java.util.List<giaction.character.Talent> talents = giaction.character.WaveTalent.create("hydro");
    @Override public java.util.List<giaction.character.Talent> talents() { return talents; }
    @Override public TalentCost upgradeFrom(int level) { return HydroMaterials.upgradeFrom(level); }
    @Override public int color() { return 0xFF4CC2F1; }
    @Override public Type weaponType() { return Type.SWORD; }
}
