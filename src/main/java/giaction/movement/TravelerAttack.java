package giaction.movement;

/** First cancellable tick, total lifetime, and the two possible wave cues. */
public enum TravelerAttack {
    NONE(0, 0, -1), HIT_1(7, 19, 4), HIT_2(5, 20, 3),
    HIT_3(8, 21, 5), HIT_4(6, 23, 4), HIT_5(16, 33, 10),
    CHARGED(16, 32, 5), PLUNGE(6, 0, -1), IMPACT(12, 28, 0);

    public enum Input { TAP, HOLD, AIR }
    public final int recover, duration, wave;
    private static final TravelerAttack[] STAGES = values();

    TravelerAttack(int recover, int duration, int wave) {
        this.recover = recover;
        this.duration = duration;
        this.wave = wave;
    }

    public static TravelerAttack byId(int id) {
        return STAGES[id & 15];
    }

    public TravelerAttack nextHit() {
        return switch (this) {
            case HIT_1 -> HIT_2;
            case HIT_2 -> HIT_3;
            case HIT_3 -> HIT_4;
            case HIT_4 -> HIT_5;
            default -> HIT_1;
        };
    }
}
