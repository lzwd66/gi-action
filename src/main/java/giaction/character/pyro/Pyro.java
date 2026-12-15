package giaction.character.pyro;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Pyro implements CharacterKit {
    private final java.util.List<giaction.character.Talent> talents = giaction.character.WaveTalent.create("pyro");
    @Override public java.util.List<giaction.character.Talent> talents() { return talents; }
    @Override public TalentCost upgradeFrom(int level) { return PyroMaterials.upgradeFrom(level); }
    @Override public int color() { return 0xFFEF7938; }
    @Override public Type weaponType() { return Type.CLAYMORE; }
}
