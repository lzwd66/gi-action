package giaction.element;

import net.minecraft.nbt.CompoundTag;
import java.util.EnumSet;
import static giaction.element.Element.*;
import static giaction.element.ElementGauge.Reaction.*;

/** Full trigger budgets are in U. Only residual auras pay the 20% attachment tax. */
public final class ElementGauge {
    private final CompoundTag layers;
    private static final double EPS = 1e-9, BASE = .02, ACCEL = .00025;
    static final int BURN_INTERVAL = 5;
    private static final double BURN_UNITS = 2;
    private final double burnRate;
    public ElementGauge(CompoundTag layers) { this(layers, 0); }
    ElementGauge(CompoundTag layers, int protection) {
        this.layers = layers;
        this.burnRate = .02 / Math.max(.01, 1 - .15 * protection);
    }

    public enum Reaction { NONE, MELT, VAPORIZE, FROZEN, SHATTER, OVERLOADED, SUPERCONDUCT, ELECTRO_CHARGED, WET, SWIRL, CRYSTALLIZE, QUICKEN, AGGRAVATE, SPREAD, BURNING, BLOOM, BURGEON, HYPERBLOOM }
    public record Result(Reaction reaction, double factor, EnumSet<Reaction> effects, int cores) {
        public Result(Reaction reaction, double factor) { this(reaction, factor, EnumSet.noneOf(Reaction.class), 0); }
    }

    public double remaining(Element e, long now) {
        if (!layers.contains(e.name())) return 0;
        var layer = layers.getCompound(e.name());
        double amount = layer.getDouble("U") - layer.getDouble("Rate") * Math.max(0, now - layer.getLong("Tick"));
        return amount > EPS ? amount : 0;
    }

    public int mask(long now) {
        int mask = 0;
        for (var e : Element.values()) if (remaining(e, now) > 0) mask |= 1 << e.ordinal();
        if (quicken(now) > 0) mask |= 1 << DENDRO.ordinal();
        if (burning(now)) mask |= 1 << PYRO.ordinal();
        if (frozen(now) > 0) mask |= 1 << CRYO.ordinal();
        return mask;
    }

    private void set(Element e, long now, double amount, double rate) {
        if (amount <= EPS) {
            layers.remove(e.name());
            return;
        }
        var layer = new CompoundTag();
        layer.putDouble("U", amount);
        layer.putDouble("Rate", rate);
        layer.putLong("Tick", now);
        layers.put(e.name(), layer);
    }

    private double consume(Element e, long now, double units) {
        double old = remaining(e, now);
        double used = Math.min(old, units);
        if (used > 0) set(e, now, old - used, layers.getCompound(e.name()).getDouble("Rate"));
        return used;
    }

    // Integrate the increasing rate exactly. After thaw the same rate recovers twice as fast.
    public double frozen(long now) {
        double u = layers.getDouble("Frozen");
        if (u <= 0) return 0;
        double dt = Math.max(0, now - layers.getLong("IceTick"));
        double left = u - dt * (layers.getDouble("IceRate") + .5 * ACCEL * dt);
        return left > EPS ? left : 0;
    }

    private double rate(long now) {
        double r = Math.max(BASE, layers.getDouble("IceRate"));
        long dt = Math.max(0, now - layers.getLong("IceTick"));
        double u = layers.getDouble("Frozen");
        long active = Math.min(dt, (long)Math.ceil((Math.sqrt(r*r + 2*ACCEL*u)-r)/ACCEL - EPS));
        return Math.max(BASE, r + ACCEL * active - 2 * ACCEL * (dt-active));
    }

    public void ice(long now, double amount) {
        layers.putDouble("IceRate", rate(now));
        layers.putLong("IceTick", now);
        layers.putDouble("Frozen", Math.max(0, amount));
    }

    public void jump(long now) {
        double left = frozen(now);
        if (left <= 0 || layers.getLong("JumpAt") == now) return;
        layers.putLong("JumpAt", now);
        ice(now, left - layers.getDouble("JumpCost"));
    }

    public double quicken(long now) {
        double elapsed = Math.max(0, now - layers.getLong("QuickTick"));
        double left = layers.getDouble("Quick") - elapsed * layers.getDouble("QuickRate");
        return left > EPS ? left : 0;
    }

    private void quicken(long now, double value, double rate) {
        layers.putLong("QuickTick", now);
        layers.putDouble("Quick", value);
        layers.putDouble("QuickRate", rate);
    }

    private double consumeQuicken(long now, double units) {
        double old = quicken(now);
        double used = Math.min(old, units);
        if (used > 0) quicken(now, old - used, layers.getDouble("QuickRate"));
        return used;
    }

    public boolean burning(long now) {
        return layers.getDouble("Burn") > EPS && now < layers.getLong("BurnUntil");
    }

    private double consumeCryo(long now, double amount) {
        double used = consume(CRYO, now, amount);
        double ice = frozen(now);
        if (ice > 0 && amount > used) {
            double spent = Math.min(ice, amount - used);
            ice(now, ice - spent);
            used += spent;
        }
        return used;
    }

    // Native ignition brings 2U of burning but never leaves a separate Pyro aura.
    Reaction reactIgnition(long now) {
        if (consumeCryo(now, BURN_UNITS * 2) > 0) return MELT;
        if (consume(HYDRO, now, BURN_UNITS * .5) > 0) {
            if (!charged(now)) layers.remove("NextShock");
            return VAPORIZE;
        }
        return NONE;
    }

    // Vanilla ignition provides a separate finite fuel supply, never a fake Dendro aura.
    boolean ignite(long now, long nativeEnd) {
        boolean fresh = !burning(now);
        if (fresh) {
            layers.putDouble("Burn", BURN_UNITS);
            layers.putLong("NextBurn", now + BURN_INTERVAL);
        }
        // Native ignition supplies time only. It neither consumes grass nor applies Pyro.
        if (nativeEnd > now) {
            layers.putLong("NativeFire", nativeEnd);
            layers.putLong("BurnUntil", fresh || !layers.contains("NextFlame") ? nativeEnd
                    : Math.max(nativeEnd, layers.getLong("BurnUntil")));
            return fresh;
        }
        if (fresh || !layers.contains("NextFlame")) layers.putLong("NextFlame", now + BURN_INTERVAL);
        double grass = remaining(DENDRO, now), quick = quicken(now);
        if (grass > 0) {
            var tag = layers.getCompound(DENDRO.name());
            if (!layers.contains("GrassRate")) layers.putDouble("GrassRate", tag.getDouble("Rate"));
            set(DENDRO, now, grass, burnRate);
        }
        if (quick > 0) {
            if (!layers.contains("OldQuickRate")) layers.putDouble("OldQuickRate", layers.getDouble("QuickRate"));
            quicken(now, quick, burnRate);
        }
        long fuelEnd = now + (long)Math.ceil(Math.max(grass, quick) / burnRate - EPS);
        layers.putLong("BurnUntil", Math.max(fuelEnd, layers.getLong("NativeFire")));
        return fresh;
    }

    void extinguish(long now) {
        if (layers.contains("GrassRate")) set(DENDRO, now, remaining(DENDRO, now), layers.getDouble("GrassRate"));
        if (layers.contains("OldQuickRate")) quicken(now, quicken(now), layers.getDouble("OldQuickRate"));
        for (String key : new String[]{"Burn","BurnUntil","NextBurn","NextFlame","BurnSource",
                "GrassRate","OldQuickRate","NativeFire"}) layers.remove(key);
    }

    private double aura(Element base, long now) {
        double amount = remaining(base, now);
        return base == PYRO && burning(now) ? Math.max(amount, layers.getDouble("Burn")) : amount;
    }

    // Incoming units act in parallel on the burning layer and its underlying Pyro.
    private double reactWith(Element base, long now, double amount) {
        double used = consume(base, now, amount);
        if (base == PYRO && burning(now)) {
            double burn = layers.getDouble("Burn");
            double spent = Math.min(amount, burn);
            if (burn - spent <= EPS) extinguish(now);
            else layers.putDouble("Burn", burn - spent);
            used = Math.max(used, spent);
        }
        return used;
    }

    // A shared one-second lock prevents both gauge consumption and shard generation.
    public Element crystallize(double units, long now) {
        if (units <= EPS || now < layers.getLong("NextCrystal")) return NEUTRAL;
        Element shard = NEUTRAL;
        for (Element base : new Element[]{ELECTRO, PYRO, CRYO, HYDRO}) {
            double used = reactWith(base, now, units * .5);
            if (used <= EPS) continue;
            if (shard == NEUTRAL) shard = base;
            units -= used * 2;
            if (units <= EPS) break;
        }
        if (shard != NEUTRAL) {
            layers.putLong("NextCrystal", now + 20);
            if (!charged(now)) layers.remove("NextShock");
        }
        return shard;
    }

    public record Spread(Element element, double units) {}
    public java.util.List<Spread> swirl(double units, long now) {
        var spread = new java.util.ArrayList<Spread>();
        for (Element base : new Element[]{ELECTRO, PYRO, CRYO, HYDRO}) {
            if (units <= EPS) break;
            double old = aura(base, now);
            if (old <= 0) continue;
            spread.add(new Spread(base, 1.25 * (old >= units / 2 ? units : old) + .95));
            units -= reactWith(base, now, units / 2) * 2;
        }
        double ice = frozen(now);
        if (units > EPS && ice > 0) {
            if (spread.stream().noneMatch(s -> s.element == CRYO))
                spread.add(new Spread(CRYO, 1.25 * (ice >= units / 2 ? units : ice) + .95));
            ice(now, ice - units / 2);
        }
        if (!charged(now)) layers.remove("NextShock");
        return spread;
    }

    public boolean charged(long now) {
        return remaining(ELECTRO, now) > 0 && remaining(HYDRO, now) > 0;
    }

    public void discharge(long now) {
        consume(ELECTRO, now, .4);
        consume(HYDRO, now, .4);
        if (charged(now)) layers.putLong("NextShock", now + 20);
        else layers.remove("NextShock");
    }

    public Result apply(Element input, double units, long now) { return apply(input, units, now, false); }

    public Result apply(Element input, double units, long now, boolean immune) {
        return apply(input, units, now, immune, false);
    }

    Result apply(Element input, double units, long now, boolean immune, boolean simultaneous) {
        var effects = EnumSet.noneOf(Reaction.class);
        if (units <= EPS || input == NEUTRAL || input == ANEMO || input == GEO) return new Result(NONE, 1);
        boolean reacted = false;
        int cores = 0;
        Reaction amp = NONE;
        double factor = 1;
        // Electro-Charged: spend only the part needed for Electro before touching Hydro.
        if ((input == PYRO || input == CRYO) && remaining(ELECTRO, now) > 0) {
            units -= consume(ELECTRO, now, units);
            effects.add(input == PYRO ? OVERLOADED : SUPERCONDUCT);
            reacted = true;
        }
        if (units > EPS && (input == PYRO || input == ELECTRO)) {
            double m = input == PYRO ? 2 : 1;
            double spent = consumeCryo(now, units * m);
            units -= spent / m;
            if (spent > 0) {
                if (input == PYRO) { amp = MELT; factor = 2; }
                else effects.add(SUPERCONDUCT);
                reacted = true;
                if (quicken(now) == 0 && remaining(DENDRO, now) == 0) units = 0;
            }
        }
        if (units > EPS && input == PYRO && amp != MELT && consume(HYDRO, now, units*.5) > 0) {
            amp = VAPORIZE; factor = 1.5; reacted = true; units = 0;
        }
        if (input == HYDRO || input == CRYO || input == ELECTRO) {
            double m = input == HYDRO ? 2 : input == CRYO ? .5 : 1;
            double spent = units > EPS ? reactWith(PYRO, now, units*m) : 0;
            if (spent > 0) {
                if (input == ELECTRO) effects.add(OVERLOADED);
                else { amp = input == CRYO ? MELT : VAPORIZE; factor = input == HYDRO ? 2 : 1.5; }
                reacted = true;
                units = input == CRYO ? 0 : units - spent/m;
            }
        }
        boolean chargedGrass = input == DENDRO && charged(now);
        if (units > EPS && (input == ELECTRO || input == DENDRO)) {
            double old = quicken(now);
            if (old > 0) effects.add(input == ELECTRO ? AGGRAVATE : SPREAD);
            double used = consume(input == ELECTRO ? DENDRO : ELECTRO, now, units);
            if (used > 0) {
                effects.add(QUICKEN);
                if (used > old) quicken(now, used, used / (100 * used + 120));
                reacted = true;
                units -= used;
            }
        }
        if (units > EPS && (input == HYDRO || input == CRYO)) {
            double used = consume(input == HYDRO ? CRYO : HYDRO, now, units);
            if (used > 0) {
                units -= used;
                reacted = true;
                if (!immune) {
                    double amount = Math.max(frozen(now), 2 * used);
                    ice(now, amount);
                    layers.putDouble("JumpCost", amount / 4);
                    effects.add(FROZEN);
                    effects.remove(SUPERCONDUCT);
                }
            }
        }
        if (input == HYDRO && units > EPS) {
            // One Hydro application consumes the two underlying auras in parallel.
            double grass = consume(DENDRO, now, units / 2);
            double quick = consumeQuicken(now, units / 2);
            if (grass + quick > 0) cores++;
        } else if (input == DENDRO) {
            if (units > EPS) {
                double water = consume(HYDRO, now, units * 2);
                if (water > 0) cores++;
                units -= water / 2;
            }
            // Electro-Charged: the remaining Hydro can also react with newly formed Quicken.
            if (chargedGrass && effects.contains(QUICKEN)) {
                double quick = consumeQuicken(now, remaining(HYDRO, now) / 2);
                if (quick > 0) {
                    consume(HYDRO, now, quick * 2);
                    cores++;
                }
            }
        }
        if (cores > 0) {
            effects.add(BLOOM);
            reacted = true;
            units = 0;
        }
        boolean ignite = units > EPS && (input == PYRO && (remaining(DENDRO,now) > 0 || quicken(now) > 0)
                || input == DENDRO && aura(PYRO,now) > 0);
        if (!reacted || ignite) {
            double old = remaining(input, now);
            double fresh = .8 * units;
            if (input == HYDRO && old == 0) effects.add(WET);
            if (fresh > old) {
                double rate = old == 0 || input == PYRO ? fresh / (50 * units + 140)
                        : layers.getCompound(input.name()).getDouble("Rate");
                set(input, now, fresh, rate);
            }
        }
        if (ignite && ignite(now, 0)) effects.add(BURNING);
        if (!charged(now)) layers.remove("NextShock");
        else if (!simultaneous && !layers.contains("NextShock") && (input == HYDRO || input == ELECTRO)) {
            effects.add(ELECTRO_CHARGED);
            discharge(now);
        }
        return simultaneous ? new Result(NONE, 1, effects, cores) : new Result(amp, factor, effects, cores);
    }
}
