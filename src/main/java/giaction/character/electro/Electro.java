package giaction.character.electro;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Electro implements CharacterKit {
    private final java.util.List<giaction.character.Talent> talents = giaction.character.WaveTalent.create("electro");
    @Override public java.util.List<giaction.character.Talent> talents() { return talents; }
    @Override public TalentCost upgradeFrom(int level) { return ElectroMaterials.upgradeFrom(level); }
    @Override public int color() { return 0xFFAF8EC1; }
    @Override public Type weaponType() { return Type.SWORD; }
}
