package giaction.party;

import giaction.GIAction;
import giaction.character.traveler_light.TravelerCombat;
import giaction.element.Crystals;
import giaction.movement.ActionMotion;
import giaction.movement.ServerActionMotion;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.IdentityHashMap;
import java.util.Map;

@Mod.EventBusSubscriber(modid=GIAction.MOD_ID)
public final class PartyDeath {
    public static final int DURATION=70;
    public interface Access {
        long giaction$downUntil();
        void giaction$downUntil(long end);
    }
    private static final Map<ServerPlayer,DamageSource> FALLEN=new IdentityHashMap<>();
    private PartyDeath() {}

    public static boolean down(Player p) {
        return p instanceof Access a && (!(p instanceof ServerPlayer sp) || FALLEN.containsKey(sp)) && a.giaction$downUntil()!=0;
    }

    public static float elapsed(Player p,float frame) {
        return DURATION+(p.level().getGameTime()-((Access)p).giaction$downUntil())+frame;
    }

    public static float opacity(Player p,float frame) {
        float t=net.minecraft.util.Mth.clamp((elapsed(p,frame)-30)/(DURATION-30),0,1);
        return 1-t*t*(3-2*t);
    }

    public static boolean begin(ServerPlayer p, DamageSource source) {
        if (!ActionMotion.of(p).giaction$active()) return false;
        if (down(p)) return true;
        if (FALLEN.containsKey(p)) return false; // final vanilla death
        FALLEN.put(p,source);
        // The vanilla entity must stay alive until the party decision. The fallen slot counts as zero.
        p.setHealth(.001F);
        ((Access)p).giaction$downUntil(p.level().getGameTime()+DURATION);
        giaction.element.ElementCombat.suspend(p,PartyHealth.active(p));
        p.stopUsingItem();
        p.stopRiding();
        p.stopFallFlying();
        p.closeContainer();
        ServerActionMotion.startSkill(p);
        Crystals.clearShield(p);
        TravelerCombat.reset(p);
        return true;
    }

    static void clear(ServerPlayer p) {
        ((Access)p).giaction$downUntil(0);
        FALLEN.remove(p);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void attack(LivingAttackEvent e) {
        if (e.getEntity() instanceof Player p && down(p)) e.setCanceled(true);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void heal(LivingHealEvent e) {
        if (e.getEntity() instanceof Player p && down(p)) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase!=TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || !down(p)) return;
        if (elapsed(p,0)>=DURATION) finish(p);
    }

    static void disconnect(ServerPlayer p) {
        if (down(p)) finish(p);
        clear(p);
    }

    private static void finish(ServerPlayer p) {
        if (ServerParty.takeOver(p)) return;
        ((Access)p).giaction$downUntil(0);
        try {
            PartyHealth.markWipe(p);
            p.setHealth(0);
            p.die(FALLEN.getOrDefault(p,p.damageSources().generic()));
        } finally {
            clear(p);
        }
    }
}
