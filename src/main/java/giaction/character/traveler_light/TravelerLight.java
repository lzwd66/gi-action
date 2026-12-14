package giaction.character.traveler_light;

import giaction.attack.sword_common_1.SwordCommon1;
import giaction.attack.sword_common_1.SwordStage;
import giaction.character.CharacterKit;
import giaction.character.Talent;
import giaction.party.CharacterProgress;
import giaction.party.CharacterProgress.Attributes;
import giaction.weapon.WeaponDefinition.Type;
import net.minecraft.util.Mth;

import java.util.List;

public final class TravelerLight implements CharacterKit {
    @Override public int color() { return 0xFFF1D39A; }
    @Override public int talentBonus(Talent talent, int lit) {
        return (talent == burst() && lit >= 3 || talent == skill() && lit >= 5) ? 3 : 0;
    }

    @Override public Type weaponType() { return Type.SWORD; }

    static final int CHARGED_STAMINA = 20;
    private static final List<Talent> TALENTS = List.of(TravelerLightTalent.values());
    @Override public List<Talent> talents() { return TALENTS; }
    @Override public TalentCost upgradeFrom(int level) { return TravelerLightMaterials.upgradeFrom(level); }
    private final SwordCommon1 attacks = new SwordCommon1(CHARGED_STAMINA, this::multiplier);

    @Override public SwordCommon1 swordCommon1() { return attacks; }

    private double multiplier(SwordStage stage, int rank, boolean secondOrHigh) {
        String key = switch (stage) {
            case HIT_1 -> "hit1";
            case HIT_2 -> "hit2";
            case HIT_3 -> "hit3";
            case HIT_4 -> "hit4";
            case HIT_5 -> "hit5";
            case CHARGED -> "charged";
            case PLUNGE -> "plunge";
            case IMPACT -> "impact";
            default -> throw new IllegalArgumentException(stage.name());
        };
        return normal().multiplier(key, rank, secondOrHigh);
    }

    // The same level belongs to two different segments before and after ascension.
    private static final int[][] BASE = {
            {912, 2342, 18, 46, 57, 147, 0},
            {3024, 4529, 59, 88, 190, 284, 0},
            {5013, 5766, 98, 113, 315, 362, 6},
            {6411, 7164, 125, 140, 402, 450, 12},
            {7648, 8401, 149, 164, 480, 527, 12},
            {8885, 9638, 174, 188, 558, 605, 18},
            {10122, 10875, 198, 212, 635, 683, 24}
    };

    @Override
    public Attributes attributes(CharacterProgress progress) {
        int level = progress.level(), ascension = progress.ascension();
        if (level == 100) return new Attributes(11627, 267, 730, 24);
        if (level == 95) return new Attributes(11251, 239, 706, 24);
        if (level == 0) return CharacterKit.super.attributes(progress);
        int start = progress.segmentStart();
        double t = (level - start) / (double) (progress.cap() - start);
        int[] row = BASE[ascension];
        return new Attributes((int) Math.round(Mth.lerp(t, row[0], row[1])),
                (int) Math.round(Mth.lerp(t, row[2], row[3])),
                (int) Math.round(Mth.lerp(t, row[4], row[5])), row[6]);
    }
}
