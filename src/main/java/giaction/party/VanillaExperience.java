package giaction.party;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class VanillaExperience {
    private VanillaExperience() {}

    public static int available(Player player) {
        long points = atLevel(player.experienceLevel)
                + Math.round(player.experienceProgress * player.getXpNeededForNextLevel());
        return (int) Math.min(Integer.MAX_VALUE, points);
    }

    static void spend(ServerPlayer player, int points) {
        int balance = available(player) - points;
        int low = 0;
        int high = player.experienceLevel;
        while (low < high) {
            int middle = low + (int) (((long) high - low + 1) / 2);
            if (atLevel(middle) > balance) {
                high = middle - 1;
            } else {
                low = middle;
            }
        }
        player.setExperienceLevels(low);
        player.setExperiencePoints((int) (balance - atLevel(low)));
        player.totalExperience = balance;
    }

    private static long atLevel(int level) {
        long n = Math.min(32768, level);
        if (n >= 30) {
            long levels = n - 30;
            return 1395 + levels * 112 + levels * (levels - 1) / 2 * 9;
        }
        if (n >= 15) {
            long levels = n - 15;
            return 315 + levels * 37 + levels * (levels - 1) / 2 * 5;
        }
        return n * (n + 6);
    }
}
