package giaction.character.dendro;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Dendro implements CharacterKit {
    private final java.util.List<giaction.character.Talent> talents = giaction.character.WaveTalent.create("dendro");
    @Override public java.util.List<giaction.character.Talent> talents() { return talents; }
    @Override public TalentCost upgradeFrom(int level) { return DendroMaterials.upgradeFrom(level); }
    @Override public int color() { return 0xFFA5C83B; }
    @Override public Type weaponType() { return Type.CATALYST; }
}
