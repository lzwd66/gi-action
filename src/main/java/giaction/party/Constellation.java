package giaction.party;

import net.minecraft.util.Mth;

public record Constellation(int lit, int obtained) {
    public static final Constellation LOCKED = new Constellation(-1, -1);
    public static final Constellation EMPTY = new Constellation(0, 0);

    public Constellation {
        obtained = Mth.clamp(obtained, -1, 6);
        lit = obtained < 0 ? -1 : Mth.clamp(lit, 0, obtained);
    }

    public boolean canLight(int number) {
        return number > 0 && number == lit + 1 && number <= obtained;
    }
}
