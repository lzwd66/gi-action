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
        // Beyond 90 there are only two discrete levels, both at ascension six.
        if (level > 90 && level < 100) level = level >= 95 ? 95 : 90;
        int minimumAscension = 0;
        while (minimumAscension < CAPS.length - 1 && level > CAPS[minimumAscension]) {
            minimumAscension++;
        }
        int maximumAscension = minimumAscension;
        if (minimumAscension < CAPS.length - 1 && level == CAPS[minimumAscension]) {
            maximumAscension++;
        }
        ascension = Mth.clamp(ascension, minimumAscension, maximumAscension);
        experience = level == 0 || level >= CAPS[ascension] ? 0 : Mth.clamp(experience, 0, NEXT[level - 1] - 1);
    }

    public record Attributes(int hp, int attack, int defense, int attackPercent) {
        public int armedAttack(int weapon) {
            return (int) Math.round((attack + weapon) * (1 + attackPercent / 100.0));
        }
    }

    public Attributes attributes(PartyCharacter character) {
        return character.kit().attributes(this);
    }

    public int segmentStart() { return ascension == 0 ? 1 : CAPS[ascension - 1]; }
    public int cap() { return Math.max(level, CAPS[ascension]); }
    public int stellaCost() { return level == 90 ? 1 : level == 95 ? 2 : 0; }
    public boolean maxed() { return level == CharacterLevels.MAX_LEVEL; }
    public boolean canAscend() { return !maxed() && level == cap(); }
    public boolean canGainExperience() { return level > 0 && level < cap(); }
    public int nextLevelExperience() { return canGainExperience() ? NEXT[level - 1] : 0; }

    public int barCapacity() {
        return canGainExperience() ? nextLevelExperience() : level > 1 ? NEXT[Math.min(level, 90) - 2] : 0;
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
        if (stellaCost() > 0) return new CharacterProgress(level + 5, 0, ascension);
        return canAscend() ? new CharacterProgress(level, 0, ascension + 1) : this;
    }
}
