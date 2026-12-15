package giaction.element;

import net.minecraft.nbt.CompoundTag;
import java.util.EnumSet;
import static giaction.element.Element.*;
import static giaction.element.ElementGauge.Reaction.*;

/** Full trigger budgets are in U. Only residual auras pay the 20% attachment tax. */
public final class ElementGauge {
    private final CompoundTag layers;
    private static final double EPS = 1e-9, BASE = .02, ACCEL = .00025;
    public ElementGauge(CompoundTag layers) { this.layers = layers; }

    public enum Reaction { NONE, MELT, VAPORIZE, FROZEN, SHATTER, OVERLOADED, SUPERCONDUCT, ELECTRO_CHARGED, WET, SWIRL }
    public record Result(Reaction reaction, double factor, EnumSet<Reaction> effects) {
        public Result(Reaction reaction, double factor) { this(reaction, factor, EnumSet.noneOf(Reaction.class)); }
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

    public record Spread(Element element, double units) {}
    public java.util.List<Spread> swirl(double units, long now) {
        var spread = new java.util.ArrayList<Spread>();
        for (Element base : new Element[]{ELECTRO, PYRO, CRYO, HYDRO}) {
            if (units <= EPS) break;
            double old = remaining(base, now);
            if (old <= 0) continue;
            spread.add(new Spread(base, 1.25 * (old >= units / 2 ? units : old) + .95));
            units -= consume(base, now, units / 2) * 2;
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
            double hidden = consume(CRYO, now, units*m);
            units -= hidden/m;
            double ice = frozen(now);
            if (ice > 0 && units > EPS) ice(now, ice - units*m);
            if (hidden > 0 || ice > 0) {
                if (input == PYRO) { amp = MELT; factor = 2; }
                else effects.add(SUPERCONDUCT);
                reacted = true;
                units = 0;
            }
        }
        if (units > EPS && input == PYRO && consume(HYDRO, now, units*.5) > 0) {
            amp = VAPORIZE; factor = 1.5; reacted = true;
        }
        if (input == HYDRO || input == CRYO || input == ELECTRO) {
            double m = input == HYDRO ? 2 : input == CRYO ? .5 : 1;
            if (units > EPS && consume(PYRO, now, units*m) > 0) {
                if (input == ELECTRO) effects.add(OVERLOADED);
                else { amp = input == CRYO ? MELT : VAPORIZE; factor = input == HYDRO ? 2 : 1.5; }
                reacted = true;
                units = 0;
            }
        }
        if (units > EPS && (input == HYDRO || input == CRYO)) {
            double used = consume(input == HYDRO ? CRYO : HYDRO, now, units);
            if (used > 0) {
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
        if (!reacted) {
            double old = remaining(input, now);
            double fresh = .8 * units;
            if (input == HYDRO && old == 0) effects.add(WET);
            if (fresh > old) {
                double rate = old == 0 || input == PYRO ? fresh / (50 * units + 140)
                        : layers.getCompound(input.name()).getDouble("Rate");
                set(input, now, fresh, rate);
            }
        }
        if (!charged(now)) layers.remove("NextShock");
        else if (!simultaneous && !layers.contains("NextShock") && (input == HYDRO || input == ELECTRO)) {
            effects.add(ELECTRO_CHARGED);
            discharge(now);
        }
        return simultaneous ? new Result(NONE, 1, effects) : new Result(amp, factor, effects);
    }
}
