package giaction.party;

import giaction.GIAction;
import giaction.interaction.InteractionNetwork;
import giaction.movement.ServerActionMotion;
import net.minecraft.Util;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class ServerParty {
    private static final String DATA_KEY = "GIActionParty";
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private ServerParty() {}

    static void setMode(ServerPlayer player, boolean active) {
        if (player == null) {
            return;
        }
        ServerActionMotion.setActive(player, active);
        if (!active) {
            InteractionNetwork.clear(player);
        }
        if (active) {
            Session session = SESSIONS.computeIfAbsent(player.getUUID(), ignored -> new Session(load(player)));
            save(player, session.party);
            PartyNetwork.sendParty(player, session.party);
            PartyNetwork.broadcastAppearance(player, session.party.selected());
        } else if (SESSIONS.remove(player.getUUID()) != null) {
            PartyNetwork.broadcastAppearance(player, null);
        }
    }

    static void select(ServerPlayer player, int slot) {
        Session session = session(player);
        if (session == null || !player.isAlive()) {
            return;
        }
        long now = Util.getMillis();
        if (now < session.switchReadyAt) {
            return;
        }
        PartyConfiguration next = session.party.select(slot);
        if (update(player, session, next)) {
            session.switchReadyAt = now + PartyConfiguration.SWITCH_COOLDOWN_MS;
            spawnSwitchParticles(player, next.selected());
        }
    }

    static void edit(ServerPlayer player, int slot, PartyCharacter choice) {
        Session session = session(player);
        if (session != null && (!player.isAlive() || !update(player, session, session.party.edit(slot, choice)))) {
            PartyNetwork.sendParty(player, session.party);
        }
    }

    private static Session session(ServerPlayer player) {
        return player == null ? null : SESSIONS.get(player.getUUID());
    }

    public static int currentCharacterLevel(ServerPlayer player) {
        Session session = session(player);
        if (session != null) {
            PartyCharacter selected = session.party.selected();
            return selected == null ? 0 : session.party.levels().level(selected);
        }
        CompoundTag data = storedParty(player);
        CharacterLevels levels = CharacterLevels.load(data.getCompound("CharacterLevels"));
        PartyCharacter selected = PartyCharacter.fromId(data.getString("Selected"));
        if (selected == null || !levels.owns(selected)) {
            selected = levels.firstOwned();
        }
        return selected == null ? 0 : levels.level(selected);
    }

    private static boolean update(ServerPlayer player, Session session, PartyConfiguration next) {
        PartyConfiguration before = session.party;
        if (before == next) {
            return false;
        }
        session.party = next;
        save(player, next);
        PartyNetwork.sendParty(player, next);
        if (before.selected() != next.selected()) {
            PartyNetwork.broadcastAppearance(player, next.selected());
        }
        return true;
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer observer && event.getTarget() instanceof ServerPlayer player) {
            Session session = session(player);
            PartyNetwork.sendAppearance(observer, player, session == null ? null : session.party.selected());
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            setMode(player, false);
        }
    }

    private static PartyConfiguration load(ServerPlayer player) {
        CompoundTag data = storedParty(player);
        CharacterLevels levels = CharacterLevels.load(data.getCompound("CharacterLevels"));
        List<PartyCharacter> members = new ArrayList<>(PartyConfiguration.CAPACITY);
        ListTag stored = data.getList("Members", Tag.TAG_STRING);
        for (int i = 0; i < stored.size() && members.size() < PartyConfiguration.CAPACITY; i++) {
            PartyCharacter character = PartyCharacter.fromId(stored.getString(i));
            if (character != null && levels.owns(character) && !members.contains(character)) {
                members.add(character);
            }
        }
        if (members.isEmpty()) {
            PartyCharacter first = levels.firstOwned();
            return first == null ? new PartyConfiguration(List.of(), null, levels)
                    : new PartyConfiguration(List.of(first), first, levels);
        }
        PartyCharacter selected = PartyCharacter.fromId(data.getString("Selected"));
        return new PartyConfiguration(members, members.contains(selected) ? selected : members.get(0), levels);
    }

    private static CompoundTag storedParty(ServerPlayer player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getCompound(DATA_KEY);
    }

    private static void save(ServerPlayer player, PartyConfiguration party) {
        CompoundTag forgeData = player.getPersistentData();
        CompoundTag persisted = forgeData.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag data = new CompoundTag();
        ListTag members = new ListTag();
        for (PartyCharacter character : party.members()) {
            members.add(StringTag.valueOf(character.id()));
        }
        data.put("Members", members);
        if (party.selected() != null) {
            data.putString("Selected", party.selected().id());
        }
        data.put("CharacterLevels", party.levels().save());
        persisted.put(DATA_KEY, data);
        forgeData.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    private static void spawnSwitchParticles(ServerPlayer player, PartyCharacter character) {
        int color = character.color();
        DustParticleOptions dust = new DustParticleOptions(new Vector3f(
                (color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F, (color & 255) / 255F), 0.9F);
        var level = player.serverLevel();
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6;
            double radius = 0.46 + 0.015 * i;
            level.sendParticles(dust, player.getX() + Math.cos(angle) * radius, player.getY() + 0.2 + 0.11 * i,
                    player.getZ() + Math.sin(angle) * radius, 1, 0, 0, 0, 0);
        }
        level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.9, player.getZ(),
                6, 0.37, 0.45, 0.37, 0.024);
    }

    private static final class Session {
        private PartyConfiguration party;
        private long switchReadyAt;

        private Session(PartyConfiguration party) {
            this.party = party;
        }
    }
}
