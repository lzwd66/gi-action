package giaction.client;

import net.minecraft.util.Mth;

import java.util.List;

/** Client-only presentation data until the character system supplies a real party. */
final class ActionParty {
    private static final long SWITCH_COOLDOWN = 1000;
    private static final long SKILL_COOLDOWN = 3000;
    private static final long BURST_COOLDOWN = 8000;
    private static final float SKILL_CHARGE = 0.5F;

    private final List<Member> members = List.of(
            new Member("ash", 0xFFF1A36B, 1),
            new Member("reed", 0xFF8FD6AA, 1),
            new Member("flint", 0xFFD7BE83, 0.35F),
            new Member("mist", 0xFFA8C7F3, 0.65F)
    );
    private int selected;
    private long switchEnds;

    List<Member> members() {
        return members;
    }

    Member selected() {
        return members.get(selected);
    }

    int selectedIndex() {
        return selected;
    }

    void select(int index, long now) {
        if (index >= 0 && index < members.size() && index != selected && now >= switchEnds) {
            selected = index;
            switchEnds = now + SWITCH_COOLDOWN;
        }
    }

    Cooldown switchCooldown(long now) {
        return new Cooldown(Math.max(0, switchEnds - now), SWITCH_COOLDOWN);
    }

    void useSkill(long now) {
        Member member = selected();
        if (!member.skillCooldown(now).isRunning()) {
            member.skillEnds = now + SKILL_COOLDOWN;
            member.charge = Math.min(1, member.charge + SKILL_CHARGE);
        }
    }

    void useBurst(long now) {
        Member member = selected();
        if (member.burstReady(now)) {
            member.burstEnds = now + BURST_COOLDOWN;
            member.charge = 0;
        }
    }

    static final class Member {
        final String id;
        final int accent;
        private float charge;
        private long skillEnds;
        private long burstEnds;

        private Member(String id, int accent, float charge) {
            this.id = id;
            this.accent = accent;
            this.charge = charge;
        }

        float charge() {
            return charge;
        }

        boolean isCharged() {
            return charge >= 1;
        }

        boolean burstReady(long now) {
            return isCharged() && !burstCooldown(now).isRunning();
        }

        Cooldown skillCooldown(long now) {
            return new Cooldown(Math.max(0, skillEnds - now), SKILL_COOLDOWN);
        }

        Cooldown burstCooldown(long now) {
            return new Cooldown(Math.max(0, burstEnds - now), BURST_COOLDOWN);
        }
    }

    record Cooldown(long remaining, long duration) {
        boolean isRunning() {
            return remaining > 0;
        }

        float progress() {
            return Mth.clamp(remaining / (float) duration, 0, 1);
        }
    }
}
