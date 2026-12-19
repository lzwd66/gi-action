package giaction.element;

import giaction.GIAction;
import giaction.element.ReactionDamage.Origin;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Character hits share application ICD by target, caster, character and move, never by damage color. */
@Mod.EventBusSubscriber(modid = GIAction.MOD_ID)
public record ElementApplication(String move, double units, Rule rule) {
    public record Rule(int ticks, int hits) {
        public static final Rule STANDARD = new Rule(50, 3);
        public static final Rule INDEPENDENT = new Rule(0, 0);

        /** Zero hits disables the counter. A zero timer is reserved for independent applications. */
        public Rule {
            if (ticks < 0 || hits < 0 || ticks == 0 && hits != 0) throw new IllegalArgumentException("Invalid ICD");
        }
    }

    public ElementApplication(String move, double units) {
        this(move, units, Rule.STANDARD);
    }

    public ElementApplication {
        if (move.isBlank() || !Double.isFinite(units) || units < 0 || rule == null)
            throw new IllegalArgumentException("Invalid elemental application");
    }

    private record Key(UUID caster, String character, String move) {}
    private static final Map<LivingEntity, Map<Key, Window>> TARGETS = new WeakHashMap<>();

    static final class Window {
        long expires;
        int subsequent;

        boolean accept(long tick, Rule rule) {
            if (tick >= expires) {
                expires = tick + rule.ticks;
                subsequent = 0;
                return true;
            }
            if (rule.hits == 0 || ++subsequent < rule.hits) return false;
            subsequent = 0; // Counter proc deliberately leaves the time window alone.
            return true;
        }
    }

    public ElementGauge.Result apply(LivingEntity target, Element type, Origin source) {
        if (type == Element.NEUTRAL || !target.isAlive() || target.level().isClientSide)
            return new ElementGauge.Result(ElementGauge.Reaction.NONE, 1);
        if (rule.ticks > 0) {
            long now = target.level().getGameTime();
            var windows = TARGETS.computeIfAbsent(target, ignored -> new HashMap<>());
            windows.values().removeIf(w -> w.expires <= now);
            var key = new Key(source.owner(), source.character(), move);
            if (!windows.computeIfAbsent(key, ignored -> new Window()).accept(now, rule))
                return new ElementGauge.Result(ElementGauge.Reaction.NONE, 1);
        }
        return units == 0 ? Reactions.eternal(target,type,source) : Reactions.apply(target,type,units,source);
    }

    @SubscribeEvent
    public static void stop(ServerStoppedEvent event) { TARGETS.clear(); }
}
