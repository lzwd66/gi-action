package giaction.client;

import net.minecraft.util.Mth;

import java.util.Locale;

final class HealthBar {
    static final int RED = 0xFFFF675F;
    static final int DARK_RED = 0xFF743838;
    private static final int BORDER = 0xE51A232B;
    private static final int DAMAGE = 0xFFFFB06C;
    private static final long DAMAGE_HOLD_MS = 180;
    private static final long DAMAGE_SLIDE_MS = 520;

    private float ratio;
    private float trailFrom;
    private double maxHealth;
    private long damageAt;

    void update(float newRatio, double newMaxHealth, long now) {
        newRatio = Mth.clamp(newRatio, 0, 1);
        if (newMaxHealth != maxHealth || newRatio <= 0 || newRatio > ratio) {
            trailFrom = newRatio;
        } else if (newRatio < ratio) {
            trailFrom = trail(now);
            damageAt = now;
        }
        maxHealth = newMaxHealth;
        ratio = newRatio;
    }

    float ratio() {
        return ratio;
    }

    void draw(Fill fill, int x, int y, int width, int height, int trackColor, int healthColor, long now) {
        int right = x + width;
        int bottom = y + height;
        // Keep the batched world-space quads disjoint so depth sorting cannot hide a layer.
        fill.rect(x - 1, y - 1, right + 1, y, BORDER);
        fill.rect(x - 1, bottom, right + 1, bottom + 1, BORDER);
        fill.rect(x - 1, y, x, bottom, BORDER);
        fill.rect(right, y, right + 1, bottom, BORDER);

        int end = x + Math.round(width * ratio);
        int trailEnd = ratio > 0 ? x + Math.round(width * trail(now)) : end;
        if (end > x) {
            fill.rect(x, y, end, bottom, healthColor);
        }
        if (trailEnd > end) {
            fill.rect(end, y, trailEnd, bottom, DAMAGE);
        }
        if (right > trailEnd) {
            fill.rect(trailEnd, y, right, bottom, trackColor);
        }
    }

    static String display(double health) {
        return health > Long.MAX_VALUE ? String.format(Locale.ROOT, "%.2e", health)
                : Long.toString((long) Math.ceil(health));
    }

    private float trail(long now) {
        float progress = Mth.clamp((now - damageAt - DAMAGE_HOLD_MS) / (float) DAMAGE_SLIDE_MS, 0, 1);
        return Mth.lerp(progress, Math.max(ratio, trailFrom), ratio);
    }

    @FunctionalInterface
    interface Fill {
        void rect(int x1, int y1, int x2, int y2, int color);
    }
}
