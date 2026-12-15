package giaction.character.geo;

import giaction.character.CharacterKit;
import giaction.weapon.WeaponDefinition.Type;

public final class Geo implements CharacterKit {
    private final java.util.List<giaction.character.Talent> talents = giaction.character.WaveTalent.create("geo");
    @Override public java.util.List<giaction.character.Talent> talents() { return talents; }
    @Override public TalentCost upgradeFrom(int level) { return GeoMaterials.upgradeFrom(level); }
    @Override public int color() { return 0xFFFAB632; }
    @Override public Type weaponType() { return Type.POLEARM; }
}
