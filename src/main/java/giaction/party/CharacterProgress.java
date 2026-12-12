package giaction.party;

import net.minecraft.util.Mth;

public record CharacterProgress(int level, int experience, int ascension) {
    public static final int UNIT = 1000;
    public static final int FUNDS_PER_UNIT = 200;
    private static final int[] CAPS = {20, 40, 50, 60, 70, 80, 90};
    private static final int[] NEXT = {
        1000, 1325, 1700, 2150, 2625, 3150, 3725, 4350, 5000, 5700,
        6450, 7225, 8050, 8925, 9825, 10750, 11725, 12725, 13775, 14875,
        16800, 18000, 19250, 20550, 21875, 23250, 24650, 26100, 27575, 29100,
        30650, 32250, 33875, 35550, 37250, 38975, 40750, 42575, 44425, 46300,
        50625, 52700, 54775, 56900, 59075, 61275, 63525, 65800, 68125, 70475,
        76500, 79050, 81650, 84275, 86950, 89650, 92400, 95175, 98000, 100875,
        108950, 112050, 115175, 118325, 121525, 124775, 128075, 131400, 134775, 138175,
        148700, 152375, 156075, 159825, 163600, 167425, 171300, 175225, 179175, 183175,
        216225, 243025, 273100, 306800, 344600, 386950, 434425, 487625, 547200
    };

    public CharacterProgress {
        level = Mth.clamp(level, 0, CharacterLevels.MAX_LEVEL);
        int minimumAscension = 0;
        while (minimumAscension < CAPS.length - 1 && level > CAPS[minimumAscension]) {
            minimumAscension++;
        }
        int maximumAscension = minimumAscension;
        if (minimumAscension < CAPS.length - 1 && level == CAPS[minimumAscension]) {
            maximumAscension++;
        }
        ascension = Mth.clamp(ascension, minimumAscension, maximumAscension);
        experience = level == 0 || level == CAPS[ascension] ? 0 : Mth.clamp(experience, 0, NEXT[level - 1] - 1);
    }

    public record Attributes(int hp, int attack, int defense, int attackPercent) {
        public int armedAttack(int weapon) {
            return (int) Math.round((attack + weapon) * (1 + attackPercent / 100.0));
        }
    }

    // The same level belongs to two different segments before and after ascension.
    private static final int[][] LIGHT = {
            {912, 2342, 18, 46, 57, 147, 0},
            {3024, 4529, 59, 88, 190, 284, 0},
            {5013, 5766, 98, 113, 315, 362, 6},
            {6411, 7164, 125, 140, 402, 450, 12},
            {7648, 8401, 149, 164, 480, 527, 12},
            {8885, 9638, 174, 188, 558, 605, 18},
            {10122, 10875, 198, 212, 635, 683, 24}
    };

    public Attributes attributes(PartyCharacter character) {
        if (character != PartyCharacter.TRAVELER_LIGHT || level == 0) {
            return new Attributes(200 * level + 4000 * ascension, 20 * level + 40 * ascension,
                    18 * level + 36 * ascension, 0);
        }
        int start = ascension == 0 ? 1 : CAPS[ascension - 1];
        double t = (level - start) / (double) (cap() - start);
        int[] row = LIGHT[ascension];
        return new Attributes((int) Math.round(Mth.lerp(t, row[0], row[1])),
                (int) Math.round(Mth.lerp(t, row[2], row[3])),
                (int) Math.round(Mth.lerp(t, row[4], row[5])), row[6]);
    }

    public int cap() { return CAPS[ascension]; }
    public boolean maxed() { return level == CharacterLevels.MAX_LEVEL; }
    public boolean canAscend() { return !maxed() && level == cap(); }
    public boolean canGainExperience() { return level > 0 && level < cap(); }
    public int nextLevelExperience() { return canGainExperience() ? NEXT[level - 1] : 0; }

    public int barCapacity() {
        return canGainExperience() ? nextLevelExperience() : level > 1 ? NEXT[level - 2] : 0;
    }

    public int unitsToCap() {
        if (!canGainExperience()) {
            return 0;
        }
        int missing = -experience;
        for (int i = level; i < cap(); i++) {
            missing += NEXT[i - 1];
        }
        return (missing + UNIT - 1) / UNIT;
    }

    public CharacterProgress gain(long points) {
        if (!canGainExperience() || points <= 0) {
            return this;
        }
        int nextLevel = level;
        long remaining = experience + Math.min(points, Integer.MAX_VALUE);
        while (nextLevel < cap() && remaining >= NEXT[nextLevel - 1]) {
            remaining -= NEXT[nextLevel - 1];
            nextLevel++;
        }
        return new CharacterProgress(nextLevel, nextLevel == cap() ? 0 : (int) remaining, ascension);
    }

    public CharacterProgress ascend() {
        return canAscend() ? new CharacterProgress(level, 0, ascension + 1) : this;
    }
}
