package giaction.client;

import giaction.GIAction;
import giaction.world.MobStats;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = GIAction.MOD_ID, value = Dist.CLIENT)
public final class MobHealthHud {
    private static final int TEXT = 0xFFF4EDD9;
    private static final int NEAR_DISTANCE = 16;
    private static final int LEVEL_DISTANCE = 32;
    private static final int ACTION_MODE_BOSS_OFFSET = 52;
    private static final Map<LivingEntity, HealthBar> ENTITY_BARS = new WeakHashMap<>();
    private static final Map<LerpingBossEvent, HealthBar> GENERIC_BOSSES = new WeakHashMap<>();

    private MobHealthHud() {}

    @SubscribeEvent
    public static void onLivingRender(RenderLivingEvent.Post<?, ?> event) {
        Minecraft mc = Minecraft.getInstance();
        LivingEntity entity = event.getEntity();
        if (!HealthBarSettings.visible() || mc.options.hideGui || mc.player == null || entity.level() != mc.level
                || !entity.isAlive() || !MobStats.appliesTo(entity) || HealthBarSettings.excluded(entity)
                || entity.isInvisibleTo(mc.player)) {
            return;
        }
        var stats = MobStats.of(entity);
        if (stats.giaction$bossEvent().isPresent()) {
            return;
        }
        double distance = mc.player.distanceToSqr(entity);
        boolean targeted = stats.giaction$targetPlayer().filter(mc.player.getUUID()::equals).isPresent();
        if (distance > LEVEL_DISTANCE * LEVEL_DISTANCE && !targeted) {
            return;
        }
        boolean showBar = distance <= NEAR_DISTANCE * NEAR_DISTANCE || targeted;
        var pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(0, entity.getBbHeight() + (entity.hasCustomName() ? 0.72 : 0.42), 0);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(-0.025F, -0.025F, 0.025F);
        Matrix4f matrix = pose.last().pose();
        MultiBufferSource buffers = event.getMultiBufferSource();
        long now = Util.getMillis();
        if (showBar) {
            double max = displayMax(entity);
            float ratio = entity.getHealth() / entity.getMaxHealth();
            HealthBar bar = entityBar(entity, ratio, max, now);
            bar.draw((x1, y1, x2, y2, color) -> fill(buffers, matrix, x1, y1, x2, y2, color),
                    -37, 2, 74, 5, HealthBar.DARK_RED, HealthBar.RED, now);
            drawLabel(mc.font, matrix, buffers, vitals(entity, max), -9);
        } else {
            drawLabel(mc.font, matrix, buffers, Component.translatable("gui.giaction.mob_level", stats.giaction$level()), 0);
        }
        pose.popPose();
    }

    @SubscribeEvent
    public static void onBossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        Minecraft mc = Minecraft.getInstance();
        if (!HealthBarSettings.visible() || mc.level == null) {
            return;
        }
        var boss = event.getBossEvent();
        LivingEntity entity = findBoss(mc, boss.getId());
        event.setCanceled(true);
        if (entity != null && HealthBarSettings.excluded(entity)) {
            event.setIncrement(0);
            return;
        }
        long now = Util.getMillis();
        var graphics = event.getGuiGraphics();
        float ratio = boss.getProgress();
        HealthBar bar;
        Component label = boss.getName();
        if (entity != null) {
            double max = displayMax(entity);
            ratio = entity.getHealth() / entity.getMaxHealth();
            bar = entityBar(entity, ratio, max, now);
            label = label.copy().append("  ").append(vitals(entity, max));
        } else {
            bar = GENERIC_BOSSES.computeIfAbsent(boss, ignored -> new HealthBar());
            bar.update(ratio, 1, now);
        }
        int y = event.getY() + (ActionMode.isActive() ? ACTION_MODE_BOSS_OFFSET : 0);
        bar.draw(graphics::fill, event.getX(), y, 182, 5, HealthBar.DARK_RED, HealthBar.RED, now);
        graphics.drawCenteredString(mc.font, label, event.getX() + 91, y - 9, TEXT);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        GENERIC_BOSSES.clear();
        ENTITY_BARS.clear();
    }

    private static LivingEntity findBoss(Minecraft mc, UUID id) {
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity instanceof LivingEntity living && MobStats.of(living).giaction$bossEvent().filter(id::equals).isPresent()) {
                return living;
            }
        }
        return null;
    }

    private static double displayMax(LivingEntity entity) {
        var stats = MobStats.of(entity);
        return MobStats.maxHealth(entity.getAttributeValue(Attributes.MAX_HEALTH),
                stats.giaction$level(), stats.giaction$coopPlayers());
    }

    private static HealthBar entityBar(LivingEntity entity, float ratio, double max, long now) {
        var bar = ENTITY_BARS.computeIfAbsent(entity, ignored -> new HealthBar());
        bar.update(ratio, max, now);
        return bar;
    }

    private static Component vitals(LivingEntity entity, double max) {
        double health = entity.getHealth() >= entity.getMaxHealth() ? max
                : Math.min(max, Math.rint((double) entity.getHealth() * MobStats.MOB_HEALTH_UNIT));
        return Component.translatable("gui.giaction.mob_vitals", MobStats.of(entity).giaction$level(),
                HealthBar.display(health));
    }

    private static void drawLabel(Font font, Matrix4f matrix, MultiBufferSource buffers, Component label, int y) {
        font.drawInBatch(label, -font.width(label) / 2F, y, TEXT, true, matrix, buffers,
                Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }

    private static void fill(MultiBufferSource buffers, Matrix4f matrix, int x1, int y1, int x2, int y2, int color) {
        var vertices = buffers.getBuffer(RenderType.textBackground());
        vertices.vertex(matrix, x1, y2, 0).color(color).uv2(LightTexture.FULL_BRIGHT).endVertex();
        vertices.vertex(matrix, x2, y2, 0).color(color).uv2(LightTexture.FULL_BRIGHT).endVertex();
        vertices.vertex(matrix, x2, y1, 0).color(color).uv2(LightTexture.FULL_BRIGHT).endVertex();
        vertices.vertex(matrix, x1, y1, 0).color(color).uv2(LightTexture.FULL_BRIGHT).endVertex();
    }
}
