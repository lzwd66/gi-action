package giaction.character;

import giaction.attack.sword_common_1.SwordCommon1;
import giaction.party.CharacterMaterials.Cost;
import giaction.party.CharacterProgress;
import giaction.weapon.WeaponDefinition.Type;

import java.util.List;

public interface CharacterKit {
    int color();
    default int rarity() { return 5; }
    default int talentBonus(Talent talent, int lit) { return 0; }
    Type weaponType();

    record TalentCost(int ascension, int funds, List<Cost> items) {}

    default List<Talent> talents() { return List.of(); }
    default Talent normal() { return talents().get(0); }
    default Talent skill() { return talents().get(1); }
    default Talent burst() { return talents().get(2); }
    default TalentCost upgradeFrom(int level) { return null; }
    default SwordCommon1 swordCommon1() { return null; }

    default CharacterProgress.Attributes attributes(CharacterProgress progress) {
        int level = progress.level(), ascension = progress.ascension();
        return new CharacterProgress.Attributes(200 * level + 4000 * ascension, 20 * level + 40 * ascension,
                18 * level + 36 * ascension, 0);
    }
}
