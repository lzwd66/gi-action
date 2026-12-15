package giaction.character.anemo;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Anemo implements CharacterKit {
    private final java.util.List<giaction.character.Talent> talents = giaction.character.WaveTalent.create("anemo");
    @Override public java.util.List<giaction.character.Talent> talents() { return talents; }
    @Override public TalentCost upgradeFrom(int level) { return AnemoMaterials.upgradeFrom(level); }
    @Override public int color() { return 0xFF74C2A8; }
    @Override public Type weaponType() { return Type.BOW; }
}
