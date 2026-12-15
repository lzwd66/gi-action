package giaction.character.cryo;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Cryo implements CharacterKit {
    private final java.util.List<giaction.character.Talent> talents = giaction.character.WaveTalent.create("cryo");
    @Override public java.util.List<giaction.character.Talent> talents() { return talents; }
    @Override public TalentCost upgradeFrom(int level) { return CryoMaterials.upgradeFrom(level); }
    @Override public int color() { return 0xFF9FD6E3; }
    @Override public Type weaponType() { return Type.BOW; }
}
