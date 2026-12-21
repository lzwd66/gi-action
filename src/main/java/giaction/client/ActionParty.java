package giaction.client;

import giaction.element.ElementCombat;
import giaction.party.PartyCharacter;
import giaction.party.PartyConfiguration;
import giaction.party.PartyNetwork;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

final class ActionParty {
    private static final long BURST_COOLDOWN = 8000;
    private boolean synced;

    private static long lastFrame;

    static long clock() {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null) return 0;
        if (!mc.isPaused()) lastFrame = 50 * mc.level.getGameTime() + (long)(50 * mc.getFrameTime());
        return lastFrame;
    }

    private net.minecraft.nbt.CompoundTag panel = new net.minecraft.nbt.CompoundTag();

    giaction.party.CharacterStats stats(PartyCharacter c) {
        return configuration.stats(c, panel.getCompound(c.id()));
    }

    void energy(net.minecraft.nbt.CompoundTag tag) {
        panel = tag.getCompound("Panel");
        for (var m : roster.values()) {
            String key = m.character.id();
            float next = (float)(tag.getDouble(key) / giaction.element.Element.capacity(m.character));
            if (synced && m == selected() && next > m.charge) m.gainAt = clock();
            m.charge = next;
            m.pausedAt=tag.contains(key+".down") ? tag.getLong(key+".down")*50 : -1;
            if (m.pausedAt>=0) m.gainAt=-1000;
            m.skillEnds = tag.getLong(key + ".e") * 50;
            m.burstEnds = tag.getLong(key + ".q") * 50;
            if (!synced) m.burstWasReady = m.burstReady(clock());
        }
        synced = true;
    }

    private final Map<PartyCharacter, Member> roster = new EnumMap<>(PartyCharacter.class);
    private PartyConfiguration configuration = PartyConfiguration.DEFAULT;
    private List<Member> members;
    private long switchEnds;
    long downNoticeAt=-1;
    private boolean ready;
    private boolean editPending;

    ActionParty() {
        for (PartyCharacter character : PartyCharacter.values()) {
            roster.put(character, new Member(character));
        }
        members = List.of(roster.get(PartyCharacter.TRAVELER_LIGHT));
    }

    void update(PartyConfiguration updated,float[] ratios,long now) {
        if (ready && configuration.members().equals(updated.members()) && configuration.selected() != updated.selected()) {
            switchEnds = now + PartyConfiguration.SWITCH_COOLDOWN_MS;
            ActionSounds.CHARACTER_SWITCH.play();
        }
        configuration = updated;
        members = updated.members().stream().map(roster::get).toList();
        for (int i=0;i<members.size();i++) members.get(i).healthRatio=ratios[i];
        ready = true;
        editPending = false;
    }

    PartyConfiguration configuration() {
        return configuration;
    }

    boolean canEdit() {
        return ready && !editPending;
    }

    void edit(int slot, PartyCharacter choice) {
        if (canEdit()) {
            editPending = true;
            PartyNetwork.edit(slot, choice);
        }
    }

    List<Member> members() {
        return members;
    }

    Member selected() {
        return roster.get(configuration.selected());
    }

    int selectedIndex() {
        return configuration.selected() == null ? -1 : configuration.members().indexOf(configuration.selected());
    }

    void select(int index, long now) {
        if (!canEdit() || index < 0 || index >= members.size()) {
            return;
        }
        if (members.get(index).down()) {
            downNoticeAt=now;
            return;
        }
        if (index == selectedIndex()) {
            ActionSounds.CHARACTER_ALREADY_FOREGROUND.play();
        } else if (now >= switchEnds) {
            PartyNetwork.select(index);
        }
    }

    void updateBurstAvailability(long now) {
        boolean newlyReady = false;
        for (Member member : members) {
            boolean readyNow = member.burstReady(now);
            newlyReady |= readyNow && !member.burstWasReady;
            member.burstWasReady = readyNow;
        }
        if (newlyReady) {
            ActionSounds.ELEMENTAL_BURST_NOW_AVAILABLE.play();
        }
    }

    Cooldown switchCooldown(long now) {
        return new Cooldown(Math.max(0, switchEnds - now), PartyConfiguration.SWITCH_COOLDOWN_MS);
    }

    void useSkill(long now) {
        Member member = selected();
        if (member != null && !member.skillCooldown(now).isRunning()) {
            giaction.element.ElementNetwork.cast(member.character, false);
        }
    }

    void useBurst(long now) {
        Member member = selected();
        if (member != null && member.burstReady(now)) {
            giaction.element.ElementNetwork.cast(member.character, true);
        }
    }

    static final class Member {
        final PartyCharacter character;
        private float charge;
        private long pausedAt=-1;
        final HealthBar healthBar=new HealthBar();
        float healthRatio=1;

        boolean down() { return pausedAt>=0 || healthRatio<=0; }

        long gainAt = -1000;
        private long skillEnds;
        private long burstEnds;
        private boolean burstWasReady = true;

        private Member(PartyCharacter character) {
            this.character = character;
        }

        float charge() {
            return charge;
        }

        boolean isCharged() {
            return charge >= 1;
        }

        boolean burstReady(long now) {
            return !down() && isCharged() && !burstCooldown(now).isRunning();
        }

        private long burstDuration() {
            return !character.kit().talents().isEmpty() ? character.kit().burst().cooldownMillis() : BURST_COOLDOWN;
        }

        Cooldown skillCooldown(long now) {
            return new Cooldown(Math.max(0, skillEnds - (pausedAt>=0 ? pausedAt : now)), ElementCombat.skillCooldownTicks(character) * 50L);
        }

        Cooldown burstCooldown(long now) {
            return new Cooldown(Math.max(0, burstEnds - (pausedAt>=0 ? pausedAt : now)), burstDuration());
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
