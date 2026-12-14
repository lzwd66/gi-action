package giaction.attack.sword_common_1;

import net.minecraft.util.Mth;

/** First cancellable tick, total lifetime, and the two possible wave cues. */
public enum SwordStage {
    NONE(0, 0, -1), HIT_1(7, 19, 4), HIT_2(5, 20, 3),
    HIT_3(8, 21, 5), HIT_4(6, 23, 4), HIT_5(16, 33, 10),
    CHARGED(15, 31, 4), PLUNGE(6, 0, -1), IMPACT(12, 28, 0);

    public static final double NORMAL_REACH = 5.0;
    public enum Input { TAP, HOLD, AIR }
    public final int recover, duration, wave;
    private static final SwordStage[] STAGES = values();

    SwordStage(int recover, int duration, int wave) {
        this.recover = recover;
        this.duration = duration;
        this.wave = wave;
    }

    public static SwordStage byId(int id) {
        return STAGES[id & 15];
    }

    public double stepSpeed(int elapsed, double distance, double targetWidth) {
        double speed = 0;
        if (elapsed < this.wave && this == CHARGED) {
            speed = Mth.clamp(distance - 5.0, 0, 0.28);
        } else if (elapsed >= 0 && elapsed < this.wave) {
            // Spread the signed correction across the windup, stopping on the hit tick.
            double stride = NORMAL_REACH * 0.8;
            double spacing = stride + switch (this) {
                case HIT_2, HIT_4 -> -0.2;
                case HIT_3, HIT_5 -> 0.2;
                default -> 0.0;
            };
            double gap = distance - targetWidth / 2.0;
            double limit = stride / this.wave;
            speed = Mth.clamp((gap - spacing) / (this.wave - elapsed), -limit, limit);
        }
        return speed;
    }

    public int lastHitTick() {
        return this == CHARGED ? wave + 3 : wave;
    }

    public SwordStage nextHit() {
        return switch (this) {
            case HIT_1 -> HIT_2;
            case HIT_2 -> HIT_3;
            case HIT_3 -> HIT_4;
            case HIT_4 -> HIT_5;
            default -> HIT_1;
        };
    }
}
