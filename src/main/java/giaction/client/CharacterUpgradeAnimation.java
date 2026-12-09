package giaction.client;

import giaction.party.CharacterProgress;
import net.minecraft.util.Mth;

record CharacterUpgradeAnimation(CharacterProgress start, long points, long startedAt) {
    static final long DURATION_MS = 1500;

    boolean finished(long now) {
        return now - startedAt >= DURATION_MS;
    }

    Frame frame(long now) {
        double traveled = points * fraction(now, startedAt);
        long wholePoints = (long) traveled;
        CharacterProgress current = start.gain(wholePoints);
        int capacity = current.barCapacity();
        if (!current.canGainExperience()) {
            return new Frame(current, capacity, capacity);
        }
        double earned = current.experience() + traveled - wholePoints;
        double preview = Math.min(capacity, current.experience() + points - wholePoints);
        return new Frame(current, earned, preview);
    }

    static double fraction(long now, long start) {
        return Mth.clamp((now - start) / (double) DURATION_MS, 0, 1);
    }

    record Frame(CharacterProgress current, double earned, double preview) {}
}
