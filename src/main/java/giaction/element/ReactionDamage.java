package giaction.element;

import giaction.artifact.ArtifactStat;
import giaction.party.*;
import giaction.world.*;
import giaction.movement.ActionMotion;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import java.util.*;
import static giaction.element.ElementGauge.Reaction.*;

public final class ReactionDamage extends DamageSource {
    // BWIKI 游戏基本机制, character and environment tables. Post-90 playable caps use HoYoWiki.
    private static final double[] CHARACTER = {0,
            17.165, 18.535, 19.904, 21.274, 22.645, 24.649, 26.640, 28.868, 31.367, 34.143,
            37.201, 40.659, 44.446, 48.563, 53.748, 59.081, 64.420, 69.724, 75.123, 80.584,
            86.112, 91.703, 97.244, 102.812, 108.409, 113.201, 118.102, 122.979, 129.727, 136.292,
            142.670, 149.029, 155.416, 161.825, 169.106, 176.518, 184.072, 191.709, 199.556, 207.382,
            215.398, 224.165, 233.502, 243.350, 256.063, 268.543, 281.526, 295.013, 309.067, 323.601,
            336.757, 350.530, 364.482, 378.619, 398.600, 416.398, 434.386, 452.951, 472.606, 492.884,
            513.568, 539.103, 565.510, 592.538, 624.443, 651.470, 679.496, 707.794, 736.671, 765.640,
            794.773, 824.677, 851.157, 877.742, 914.229, 946.746, 979.411, 1011.223, 1044.791, 1077.443,
            1109.997, 1142.976, 1176.369, 1210.184, 1253.835, 1288.952, 1325.484, 1363.456, 1405.097, 1446.853,
            1488.215, 1528.444, 1580.367, 1630.847, 1561.47, 1780.453, 1847.322, 1911.474, 1972.864, 1674.81};
    private static final double[] ENVIRONMENT = {0,
            17.165, 18.535, 19.904, 21.274, 22.645, 24.649, 26.640, 28.868, 31.367, 34.143,
            37.201, 40.659, 44.446, 48.563, 53.748, 59.081, 64.420, 69.724, 75.123, 80.584,
            86.112, 91.703, 97.244, 102.812, 108.409, 113.201, 118.102, 122.979, 129.727, 136.292,
            142.670, 149.029, 155.416, 161.825, 169.106, 176.518, 184.072, 191.709, 199.556, 207.382,
            215.398, 224.165, 233.502, 243.350, 256.063, 268.543, 281.526, 295.013, 309.067, 323.601,
            336.757, 350.530, 364.482, 378.619, 398.600, 416.398, 434.386, 452.566, 471.426, 490.481,
            509.504, 532.771, 556.393, 580.103, 607.894, 630.201, 652.866, 675.186, 697.782, 720.170,
            742.454, 765.205, 784.374, 803.401, 830.920, 854.403, 877.759, 900.117, 923.766, 946.370,
            968.634, 991.029, 1013.527, 1036.132, 1066.623, 1089.964, 1114.964, 1141.662, 1171.941, 1202.813,
            1233.939, 1264.699, 1305.689, 1346.084, 1411.738, 1468.874, 1524.041, 1576.966, 1627.613, 1674.809};

    private static final String NATURAL_FIRE = "natural_fire";
    private static final double ENVIRONMENT_MASTERY = 50;
    private static final int[] FIRE_LEVELS = {1, 20, 20, 40, 40, 50, 65, 80, 80};

    public record Origin(UUID owner, String character, int level, double mastery) {
        public static Origin player(ServerPlayer player, PartyConfiguration party) {
            var c = party.selected();
            return new Origin(player.getUUID(), c.id(), party.levels().level(c),
                    CombatPanel.stats(player,party,c).total(ArtifactStat.ELEMENTAL_MASTERY));
        }
        public static Origin environment(LivingEntity target) {
            return new Origin(null, "", levelOf(target), ENVIRONMENT_MASTERY);
        }
        static Origin naturalFire(LivingEntity target) {
            int world = WorldLevel.get(target.level().getServer()).value();
            return new Origin(null, NATURAL_FIRE, FIRE_LEVELS[world - WorldLevel.MIN], ENVIRONMENT_MASTERY);
        }
        CompoundTag save() {
            var tag = new CompoundTag();
            if (owner != null) tag.putUUID("Owner", owner);
            tag.putString("Character", character);
            tag.putInt("Level", level);
            tag.putDouble("EM", mastery);
            return tag;
        }
        static Origin load(CompoundTag tag) {
            return new Origin(tag.hasUUID("Owner") ? tag.getUUID("Owner") : null, tag.getString("Character"),
                    tag.getInt("Level"), tag.getDouble("EM"));
        }
    }

    public static int levelOf(LivingEntity target) {
        if (target instanceof ServerPlayer p) {
            var party = ServerParty.combatParty(p);
            var c = ActionMotion.of(p).giaction$active() ? party.selected() : PartyCharacter.TRAVELER_LIGHT;
            return c == null ? 1 : party.levels().level(c);
        }
        return target instanceof ArmorStand ? 20 : MobStats.of(target).giaction$level();
    }

    public static double resistance(LivingEntity target, Element type) {
        if (target instanceof ServerPlayer p && ActionMotion.of(p).giaction$active()) {
            var party = ServerParty.combatParty(p);
            if (party.selected() != null)
                return CombatPanel.defense(p, party, party.selected()).resistance(DamageAttribute.from(type));
        }
        return (target instanceof Player ? 0 : .1) + environmentResistance(target, type);
    }

    public static double environmentResistance(LivingEntity target, Element type) {
        double res = 0;
        if (type == Element.PYRO) res += Reactions.fireProtectionResistance(target);
        if (type == Element.NEUTRAL) {
            if (target.getPersistentData().getLong("GISuperconduct") > target.level().getGameTime()) res -= .4;
        }
        return res - giaction.character.traveler_light.TravelerCombat.reduction(target,type);
    }

    public static double defense(LivingEntity target, int level) {
        if (target instanceof ServerPlayer p) {
            var party = ServerParty.combatParty(p);
            var c = ActionMotion.of(p).giaction$active() ? party.selected() : PartyCharacter.TRAVELER_LIGHT;
            return c == null ? 1 : DamageFormula.playerDefense(CombatPanel.defense(p,party,c).total(ArtifactStat.DEF), level);
        }
        return DamageFormula.monsterDefense(levelOf(target), level, 0, 0);
    }

    private static double masteryFactor(double mastery) {
        return 1 + 16 * mastery / (2000 + mastery);
    }

    private static double base(Origin source) {
        return (source.owner == null ? ENVIRONMENT : CHARACTER)[Math.min(100, Math.max(1, source.level))];
    }

    public static double additive(ElementGauge.Result result, Origin source) {
        double ratio = result.effects().contains(AGGRAVATE) ? 1.15 : result.effects().contains(SPREAD) ? 1.25 : 0;
        return ratio * base(source) * (1 + 5 * source.mastery / (1200 + source.mastery));
    }

    public interface BurnTarget {
        void giaction$burn(ReactionDamage source, float amount);
    }

    public final ElementGauge.Reaction reaction;
    public final DamageAttribute attribute;

    private final UUID ownerId;

    private ReactionDamage(LivingEntity target, ElementGauge.Reaction reaction, Element element, ServerPlayer owner, UUID ownerId) {
        super(target.level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(CharacterHit.STRIKE), owner);
        this.reaction = reaction;
        this.attribute = DamageAttribute.from(element);
        this.ownerId = ownerId;
    }

    @Override
    public Component getLocalizedDeathMessage(LivingEntity victim) {
        if (victim instanceof Player && (reaction == BLOOM || reaction == BURGEON || reaction == HYPERBLOOM))
            return Component.translatable("death.attack.generic", victim.getDisplayName());
        if (reaction != BURNING) return super.getLocalizedDeathMessage(victim);
        // Do not let a previous attacker take credit for environmental or self-inflicted fire.
        if (ownerId != null && !ownerId.equals(victim.getUUID())) {
            Component name = getEntity() == null ? null : getEntity().getDisplayName();
            var server = victim.getServer();
            if (name == null && server != null && server.getProfileCache() != null) {
                name = server.getProfileCache().get(ownerId)
                        .<Component>map(profile -> Component.literal(profile.getName())).orElse(null);
            }
            if (name != null)
                return Component.translatable("death.attack.giaction.burning", victim.getDisplayName(), name);
        }
        return Component.translatable("death.attack.inFire", victim.getDisplayName());
    }

    // Damage ICD is independent of gauge consumption.
    private record Gate(ElementGauge.Reaction reaction, Element kind, UUID owner, String character) {}
    private static final Map<LivingEntity, Map<Gate, Deque<Long>>> recent = new WeakHashMap<>();
    private static boolean accepts(LivingEntity target, ElementGauge.Reaction reaction, Origin source, long now, Element kind) {
        if (reaction == SHATTER || reaction == BURNING) return true;
        var gates = recent.computeIfAbsent(target, k -> new HashMap<>());
        gates.values().removeIf(h -> h.getLast() <= now - 10);
        // All casters share the target's Swirl window for each infused element.
        var key = switch (reaction) {
            case BLOOM, BURGEON, HYPERBLOOM -> new Gate(BLOOM, null, source.owner, source.character);
            case ELECTRO_CHARGED, SWIRL -> new Gate(reaction, kind, null, "");
            default -> new Gate(reaction, kind, source.owner, source.character);
        };
        var times = gates.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!times.isEmpty() && times.getFirst() <= now-10) times.removeFirst();
        if (times.size() >= (reaction == SUPERCONDUCT || reaction == SWIRL || key.reaction == BLOOM ? 2 : 1)) return false;
        times.addLast(now);
        return true;
    }

    static void trigger(LivingEntity center, ElementGauge.Reaction reaction, Origin source) {
        spread(center, reaction, source, List.of());
    }

    static void spread(LivingEntity center, ElementGauge.Reaction reaction, Origin source, List<ElementGauge.Spread> batch) {
        int radius = switch (reaction) {
            case SHATTER -> 0;
            case BURNING -> 1;
            case ELECTRO_CHARGED -> 8;
            case SWIRL -> 6;
            default -> 5;
        };
        var level = center.level();
        var server = level.getServer();
        var owner = source.owner == null ? null : server.getPlayerList().getPlayer(source.owner);
        var point = center.getBoundingBox().getCenter();
        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel)
            for (var part : batch) DendroCore.area(serverLevel, point, radius, radius, part.element(), source);
        var targets = radius == 0 ? List.of(center) : level.getEntitiesOfClass(LivingEntity.class,
                new net.minecraft.world.phys.AABB(point, point).inflate(radius));
        for (var target : targets) {
            if (!target.isAlive() || target.isSpectator() || target.getBoundingBox().distanceToSqr(point) > radius*radius) continue;
            if (reaction != BURNING && source.owner != null && (source.owner.equals(target.getUUID()) || owner != null && owner.isAlliedTo(target)
                    || WorldLevel.get(server).rules(TargetRules.Group.ATTACK).matches(owner, target))) continue;
            if (reaction == ELECTRO_CHARGED && target != center && !Reactions.wet(target)) continue;
            // Only simultaneous transfers to a previously empty target share this exception.
            boolean simultaneous = batch.size() > 1 && target != center && new ElementGauge(
                    target.getPersistentData().getCompound(Reactions.KEY)).mask(level.getGameTime()) == 0;
            if (batch.isEmpty()) resolve(center, target, reaction, source, owner, null, false);
            for (var part : batch) resolve(center, target, reaction, source, owner, part, simultaneous);
        }
    }

    static void bloom(net.minecraft.server.level.ServerLevel level, net.minecraft.world.phys.Vec3 point,
                      ElementGauge.Reaction kind, Origin source) {
        int radius = kind == HYPERBLOOM ? 1 : 5;
        var owner = source.owner == null ? null : level.getServer().getPlayerList().getPlayer(source.owner);
        var rules = WorldLevel.get(level.getServer()).rules(TargetRules.Group.ATTACK);
        var area = new net.minecraft.world.phys.AABB(point, point).inflate(radius);
        for (var target : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (!target.isAlive() || target.isSpectator() || target instanceof ArmorStand
                    || target.getBoundingBox().distanceToSqr(point) > radius * radius) continue;
            if (!(target instanceof Player) && (rules.matches(owner, target)
                    || owner != null && owner.isAlliedTo(target))) continue;
            // The 0U hit never feeds back into attachment or core creation.
            resolve(target, target, kind, source, owner, null, false);
        }
    }

    private static void resolve(LivingEntity center, LivingEntity target, ElementGauge.Reaction reaction,
                                Origin source, ServerPlayer owner, ElementGauge.Spread swirl, boolean simultaneous) {
        var point = center.getBoundingBox().getCenter();
        long now = target.level().getGameTime();
        if (reaction == SUPERCONDUCT) target.getPersistentData().putLong("GISuperconduct", now + 240);
        double amp = 1, extra = 0;
        ElementGauge.Result result = null;
        if (swirl != null && target != center) {
            result = Reactions.apply(target, swirl.element(), swirl.units(), source, simultaneous);
            if (swirl.element() == Element.HYDRO) return;
            amp = Reactions.amplification(result, source.mastery);
            extra = additive(result, source);
        }
        boolean allowed = accepts(target, reaction, source, now, swirl == null ? null : swirl.element());
        if (allowed && !(target instanceof ArmorStand)) {
            double base = base(source);
            Element element = switch (reaction) {
                case BLOOM, BURGEON, HYPERBLOOM -> Element.DENDRO;
                case SWIRL -> swirl.element();
                case OVERLOADED, BURNING -> Element.PYRO;
                case SUPERCONDUCT -> Element.CRYO;
                case ELECTRO_CHARGED -> Element.ELECTRO;
                default -> Element.NEUTRAL;
            };
            double coefficient = switch (reaction) {
                case SWIRL -> .6;
                case OVERLOADED -> 2.75;
                case BURNING -> .25;
                case SUPERCONDUCT -> 1.5;
                case ELECTRO_CHARGED, BLOOM -> 2;
                case BURGEON, HYPERBLOOM -> 3;
                default -> 3;
            };
            boolean natural = reaction == BURNING && source.owner == null && NATURAL_FIRE.equals(source.character);
            double defense = natural ? defense(target, source.level) : 1;
            if (natural) base = 100 / masteryFactor(50);
            double mastery = masteryFactor(source.mastery);
            double res = DamageFormula.resistance(DamageAttribute.from(element).resistance(target));
            double raw = base * defense * coefficient * mastery + extra;
            boolean recoil = target instanceof Player && (reaction == BLOOM || reaction == BURGEON || reaction == HYPERBLOOM);
            double damage = amp * raw * res * (recoil ? .05 : 1);
            var units = target instanceof Player ? HealthUnits.CHARACTER : HealthUnits.MOB;
            // Player recoil comes from the core. A player attacker here makes vanilla
            // reject even self-damage on PvP-disabled servers and friendly-fire-disabled teams.
            var hit = new ReactionDamage(target, reaction, element, recoil ? null : owner, source.owner);
            var trace = DamageDebug.begin(target, hit);
            if (trace != null) {
                trace.base("level", base);
                trace.reaction(reaction, source.mastery, coefficient * mastery, false);
                if (natural) trace.factor("defense", defense);
                if (result != null) trace.reactions(result, source.mastery, extra, amp);
                if (res != 1) trace.factor("resistance", res);
                if (recoil) trace.factor("bloom_recoil", .05);
            }
            float amount = (float) units.vanilla(damage);
            if (reaction == BURNING) ((BurnTarget) target).giaction$burn(hit, amount);
            else target.hurt(hit, amount);
        }
        if (allowed && reaction == OVERLOADED && PlayerStagger.allows(target)) {
            var from = target == center && owner != null ? owner.position() : point;
            double x = from.x-target.getX(), z = from.z-target.getZ();
            if (x*x+z*z < 1e-6) x = 1;
            target.knockback(1, x, z);
            target.hurtMarked = true;
        }
    }
}
