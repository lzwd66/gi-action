package giaction.party;

import giaction.artifact.ArtifactStat;
import giaction.world.HealthUnits;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import static giaction.party.PartyCharacter.TRAVELER_LIGHT;

/** Inactive health in vanilla units. The active health always lives on the player. */
final class PartyHealth {
    private static final String KEY="GIActionHealth", ACTIVE="Active", BODY="Body";

    private static CompoundTag data(ServerPlayer p) {
        var root=p.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG)) root.put(Player.PERSISTED_NBT_TAG,new CompoundTag());
        var persisted=root.getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY)) persisted.put(KEY,new CompoundTag());
        return persisted.getCompound(KEY);
    }

    private static String key(PartyCharacter c) { return c==TRAVELER_LIGHT ? BODY : c.id(); }

    static PartyCharacter active(ServerPlayer p) {
        var tag=data(p);
        var c=PartyCharacter.fromId(tag.getString(ACTIVE));
        return c==null ? TRAVELER_LIGHT : c;
    }

    static float[] ratios(ServerPlayer p,PartyConfiguration party) {
        var tag=data(p);
        var ratios=new float[party.members().size()];
        for (int i=0;i<ratios.length;i++) {
            var c=party.members().get(i);
            if (c==party.selected()) ratios[i]=PartyDeath.down(p) ? 0 : p.getHealth()/p.getMaxHealth();
            else if (!tag.contains(key(c))) ratios[i]=1;
            else {
                float max=(float)HealthUnits.CHARACTER.vanilla(party.stats(c).total(ArtifactStat.HP));
                ratios[i]=net.minecraft.util.Mth.clamp(tag.getFloat(key(c))/Math.max(.001f,max),0,1);
            }
        }
        return ratios;
    }

    static boolean alive(ServerPlayer p, PartyCharacter c) {
        if (c==null) return false;
        if (c==active(p)) return p.isAlive() && !PartyDeath.down(p);
        var tag=data(p);
        return !tag.contains(key(c)) || tag.getFloat(key(c))>0;
    }

    static PartyConfiguration firstAlive(ServerPlayer p, PartyConfiguration party) {
        for (int i=0;i<party.members().size();i++)
            if (alive(p,party.members().get(i))) return party.select(i);
        return null;
    }

    static void apply(ServerPlayer p,PartyConfiguration party,PartyCharacter next,boolean fallen) {
        var tag=data(p);
        var old=active(p);
        float hp=p.getHealth();
        if (old!=next) {
            tag.putFloat(key(old),fallen ? 0 : hp);
            hp=tag.contains(key(next)) ? tag.getFloat(key(next)) : Float.MAX_VALUE;
            tag.remove(key(next));
            if (next==TRAVELER_LIGHT) {
                tag.remove(ACTIVE);
                if (hp<=0) {
                    hp=1;
                    giaction.element.ElementCombat.resume(p,next);
                }
            } else tag.putString(ACTIVE,next.id());
        }
        // Keep absolute health when upgrading. A max-HP decrease can only clamp it.
        ServerParty.installHealth(p,party,next,hp,false);
    }

    static void markWipe(ServerPlayer p) { data(p).putBoolean("Wipe",true); }
    static boolean wiped(ServerPlayer p) { return data(p).getBoolean("Wipe"); }

    static void respawn(ServerPlayer p,PartyConfiguration party,boolean activeMode) {
        var tag=data(p);
        tag.remove("Wipe");
        var next=activeMode ? party.selected() : TRAVELER_LIGHT;
        tag.remove(ACTIVE);
        if (next!=TRAVELER_LIGHT) tag.putString(ACTIVE,next.id());
        for (var c:party.members()) {
            giaction.element.ElementCombat.resume(p,c);
            float max=(float)HealthUnits.CHARACTER.vanilla(party.stats(c).total(ArtifactStat.HP));
            tag.putFloat(key(c),.4f*max);
        }
        float hp=tag.contains(key(next)) ? Math.max(1,tag.getFloat(key(next))) : p.getHealth();
        tag.remove(key(next));
        ServerParty.installHealth(p,party,next,hp,party.members().contains(next));
    }
}
