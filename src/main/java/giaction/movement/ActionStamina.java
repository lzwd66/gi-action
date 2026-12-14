package giaction.movement;

public final class ActionStamina {
    // Fixed-point units keep recovery and glide drain exact at 20 TPS.
    private static final int UNITS_PER_POINT = 1000;
    public static final int MAX = 240 * UNITS_PER_POINT;
    public static final int SEGMENT = 100 * UNITS_PER_POINT;
    public static final int RECOVERY_PER_TICK = 25 * UNITS_PER_POINT / 20;
    public static final int RECOVERY_DELAY_TICKS = 20;
    public static final int DASH_COST = 40 * UNITS_PER_POINT;
    public static final int CLIMB_JUMP_COST = 25 * UNITS_PER_POINT;
    public static final int GLIDE_PER_TICK = 5 * UNITS_PER_POINT / 20;
    public static final int CLIMB_PER_BLOCK = 4 * UNITS_PER_POINT;

    private ActionStamina() {}

    public static int units(int points) { return points * UNITS_PER_POINT; }
}
