package giaction.world;

import giaction.GIAction;
import giaction.element.ElementGauge.Reaction;
import giaction.element.ElementGauge.Result;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/** Server-thread only. Keep raw inputs until tick end and format only the winning hit. */
@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public final class DamageDebug {
    private static final Set<UUID> watchers = new HashSet<>();
    private static final Map<UUID, Winner> best = new HashMap<>();
    private static final Map<LivingEntity, Map<DamageSource, DamageDebug>> pending = new IdentityHashMap<>();
    private record Winner(double amount, DamageAttribute attribute, String tag, Component victim, DamageDebug trace) {}
    private record Row(String key, String operator, double value, Reaction reaction, double mastery) {}
    private final List<Row> rows = new ArrayList<>();
    private double calculated;
    private Component inputs;

    public void mixed(double attack, double mastery, double scaled) {
        inputs = text("inputs", number(attack), number(mastery));
        base("mixed", scaled);
    }

    static void subscribe(ServerPlayer player, boolean enabled) {
        if (player == null) return;
        if (enabled) watchers.add(player.getUUID());
        else {
            watchers.remove(player.getUUID());
            best.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) subscribe(p, false);
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) {
        watchers.clear();
        pending.clear();
        best.clear();
    }

    public static DamageDebug begin(LivingEntity victim, DamageSource source) {
        if (victim.level().isClientSide || watchers.isEmpty()) return null;
        var trace = new DamageDebug();
        pending.computeIfAbsent(victim, ignored -> new IdentityHashMap<>()).put(source, trace);
        return trace;
    }

    public void base(String key, double amount) {
        calculated = amount;
        rows.add(new Row(key, "", amount, null, 0));
    }

    public void factor(String key, double factor) {
        calculated *= factor;
        rows.add(new Row(key, "× ", factor, null, 0));
    }

    public void reaction(Reaction reaction, double mastery, double value, boolean additive) {
        if (additive) calculated += value;
        else calculated *= value;
        rows.add(new Row("reaction", additive ? "+ " : "× ", value, reaction, mastery));
    }

    public void reactions(Result result, double mastery, double extra, double amp) {
        if (extra != 0) reaction(result.effects().contains(Reaction.SPREAD) ? Reaction.SPREAD : Reaction.AGGRAVATE,
                mastery, extra, true);
        if (result.reaction() != Reaction.NONE) reaction(result.reaction(), mastery, amp, false);
    }

    public void vanilla(LivingEntity victim, double amount) {
        base("base", amount);
        factor("units", (victim instanceof Player ? HealthUnits.CHARACTER : HealthUnits.MOB).display(1));
    }

    static void record(LivingEntity victim, DamageSource source, double amount) {
        if (watchers.isEmpty()) return;
        var traces = pending.get(victim);
        var trace = traces == null ? null : traces.remove(source);
        Winner winner = null;
        for (var id : watchers) {
            var player = victim.getServer().getPlayerList().getPlayer(id);
            if (player == null || player.level() != victim.level() || player.distanceToSqr(victim) > 32 * 32) continue;
            var previous = best.get(id);
            if (previous != null && previous.amount >= amount) continue;
            if (winner == null) winner = new Winner(amount, DamageAttribute.of(source), DamageAttribute.markup(source), victim.getDisplayName(), trace);
            best.put(id, winner);
        }
    }

    @SubscribeEvent
    public static void flush(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!pending.isEmpty()) pending.clear();
        if (best.isEmpty()) return;
        var players = event.getServer().getPlayerList();
        best.forEach((id, hit) -> {
            var player = players.getPlayer(id);
            if (player != null) player.sendSystemMessage(format(hit));
        });
        best.clear();
    }

    private static String number(double n) {
        if (!Double.isFinite(n)) return Double.toString(n);
        return java.math.BigDecimal.valueOf(n).setScale(4, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable("giaction.debug." + key, args);
    }

    private static Component format(Winner hit) {
        var message = text("title", hit.victim);
        message.append("--------");
        if (hit.trace != null) {
            if (hit.trace.inputs != null) message.append("\n").append(hit.trace.inputs);
            for (Row row : hit.trace.rows) {
                message.append("\n");
                if (row.reaction != null) {
                    var name = Component.translatable("giaction." + row.reaction.name().toLowerCase(Locale.ROOT))
                            .withStyle(style -> style.withColor(DamageNumbers.reactionColor(row.reaction) & 0xFFFFFF));
                    String tag = switch (row.reaction) {
                        case OVERLOADED, MELT, VAPORIZE -> row.reaction.name().toLowerCase(Locale.ROOT);
                        case BURGEON -> "pyro";
                        case HYPERBLOOM -> "electro";
                        case BLOOM, SPREAD -> "dendro";
                        case CRYSTALLIZE -> "geo";
                        default -> null;
                    };
                    var label = tag == null ? name : Component.literal("⟡"+tag+"{").append(name).append("}");
                    message.append(text("reaction", label, number(row.mastery)));
                } else message.append(text(row.key));
                message.append("  " + row.operator + number(row.value));
            }
            // Shields, absorption and other mods can change the amount after our calculation.
            double delta = hit.amount - hit.trace.calculated;
            if (Math.abs(delta) > Math.max(.0001, hit.amount * 1e-6))
                message.append("\n").append(text("adjust")).append((delta > 0 ? "  + " : "  − ") + number(Math.abs(delta)));
        }
        message.append("\n");
        return message.append("⟡"+hit.tag+"{").append(hit.attribute.title()).append(" · ")
                .append(text("total", number(hit.amount))).append("}");
    }
}
