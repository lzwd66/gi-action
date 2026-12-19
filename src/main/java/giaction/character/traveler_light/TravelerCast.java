package giaction.character.traveler_light;

/** Lengths in ticks. Only the first part is action-locked. */
public enum TravelerCast {
    NONE(0,0), SKILL(4,13), RAIN(40,46), SLASH(40,51);

    private static final TravelerCast[] VALUES = values();
    public final int lock, length;

    TravelerCast(int lock, int length) {
        this.lock = lock;
        this.length = length;
    }

    public int flags() { return ordinal() << 16; }
    public static TravelerCast fromFlags(int flags) { return VALUES[flags >> 16 & 3]; }
}
